-- The computer in g14's rig (place.cmds). It writes one PASS, FAIL or INFO line per check to result.txt
-- and DONE at the end; run_matrix.sh reads the file. It is a command computer so it can break a wall.
local out = fs.open("result.txt", "w")
local function report(line) out.writeLine(line) out.flush() end
local function check(name, ok, detail)
  report((ok and "PASS " or "FAIL ") .. name .. " (" .. textutils.serialise(detail, { compact = true }) .. ")")
end

-- Whether `condition` becomes true within `seconds`.
local function eventually(seconds, condition)
  for _ = 1, seconds * 4 do
    if condition() then return true end
    sleep(0.25)
  end
  return false
end

-- CC: Tweaked's Fabric build has methods for items only, for any mod. play.py leaves this file there to say so.
local TANKS = not fs.exists("no-tank-methods")

local function main()
  sleep(3)
  local modem
  for _, side in ipairs(rs.getSides()) do
    if peripheral.hasType(side, "modem") then modem = peripheral.wrap(side) end
  end

  -- What each block offers through a modem.
  local function methods(name)
    local list = modem.getMethodsRemote(name) or {}
    table.sort(list)
    return table.concat(list, " ")
  end
  local seen = {}
  for _, name in ipairs(modem.getNamesRemote()) do
    if name:find("^forgeweave:") then
      local types = { modem.getTypeRemote(name) }
      if not seen[types[1]] then
        report("INFO " .. table.concat(types, ",") .. ": " .. methods(name))
        seen[types[1]] = true
      end
    end
  end

  -- The first block of a type for which `test` holds.
  local function find(type, test)
    for _, name in ipairs(modem.getNamesRemote()) do
      if modem.hasTypeRemote(name, type) then
        local p = peripheral.wrap(name)
        if not test or test(p) then return p, name end
      end
    end
  end
  local function lava(p) if not TANKS then return nil end local tank = p.tanks()[1] return tank and tank.amount or 0 end
  local function need(type, methodList, test)
    local p, name = find(type, test)
    local missing = {}
    for method in methodList:gmatch("%S+") do
      if not p or not p[method] then missing[#missing + 1] = method end
    end
    check(type .. " offers " .. methodList, #missing == 0, missing)
    return p, name
  end

  local ITEMS, FLUIDS = "size list getItemDetail pushItems pullItems", TANKS and "tanks pushFluid pullFluid" or ""
  local core, coreName = need("forgeweave:standard_core",
    ITEMS .. " isFormed getTier getSize getFuel getFluids getItems")
  local endCore = need("forgeweave:end_core", ITEMS)
  local chute, chuteName = need("forgeweave:seared_chute", ITEMS)
  local duct, ductName = need("forgeweave:seared_duct", ITEMS .. " " .. FLUIDS)
  local tank, tankName, reservoir, reservoirName, drain, drainName
  if TANKS then
  tank, tankName = need("forgeweave:seared_tank", FLUIDS, function(p) return lava(p) == 4000 end)
  reservoir, reservoirName = need("forgeweave:seared_drain", FLUIDS, function(p) return lava(p) == 500 end)
  drain, drainName = need("forgeweave:seared_drain", FLUIDS, function(p) return lava(p) == 0 end)
  end
  local table_, tableName = need("forgeweave:casting_table", ITEMS .. " " .. FLUIDS .. " getCoolingProgress",
    function(p) return not p.list()[1] end)
  local basin = need("forgeweave:casting_basin", ITEMS .. " " .. FLUIDS .. " getCoolingProgress")
  local patterns, patternsName = need("forgeweave:pattern_chest", ITEMS)
  local parts, partsName = need("forgeweave:part_chest", ITEMS)
  local furnace, furnaceName = need("forgeweave:seared_furnace_controller", ITEMS)
  local energized, energizedName = need("forgeweave:energized_tank", TANKS and FLUIDS .. " getEnergy getEnergyCapacity" or "")
  local faucet = need("forgeweave:faucet", "isPouring pour stop")
  local barrel, barrelName = need("minecraft:barrel", ITEMS)
  check("a chest next to the computer needs no modem", peripheral.hasType("top", "inventory"), { peripheral.getType("top") })
  check("a Forgeweave tool has item details", barrel.getItemDetail(6).displayName == "Iron Pickaxe", barrel.getItemDetail(6).displayName)

  -- Item filters.
  check("the core refuses sticks", barrel.pushItems(coreName, 2) == 0)
  check("the core takes one ingot per slot", barrel.pushItems(coreName, 1) == 2, core.list())
  check("the chute shares the core's slots", chute.list()[1] and chute.list()[1].name == "minecraft:iron_ingot", chute.list())
  check("the chute refuses sticks", barrel.pushItems(chuteName, 2) == 0)
  check("the chute gives an unmelted item back", chute.pushItems(barrelName, 1) == 1)
  check("the pattern chest refuses sticks", barrel.pushItems(patternsName, 2) == 0)
  check("the pattern chest takes a cast", barrel.pushItems(patternsName, 3, 1) == 1)
  check("the part chest refuses sticks", barrel.pushItems(partsName, 2) == 0)
  check("the casting table takes a cast", barrel.pushItems(tableName, 3, 1) == 1)
  check("the casting table keeps its cast", table_.pushItems(barrelName, 1) == 0)
  check("the duct's filter slot refuses sticks", barrel.pushItems(ductName, 2) == 0)

  -- Fluid filters.
  if TANKS then
  check("a tank pushes lava into the drain", tank.pushFluid(drainName, 1000) == 1000, drain.tanks())
  check("a duct with no filter passes nothing", duct.pushFluid(tankName) == 0)
  check("the duct takes a lava bucket as its filter", barrel.pushItems(ductName, 4) == 1)
  check("the duct then passes lava", duct.pushFluid(tankName, 400) == 400, drain.tanks())
  check("the casting table refuses lava", tank.pushFluid(tableName, 100) == 0)
  check("the reservoir takes lava through its drain", tank.pushFluid(reservoirName, 100) == 100, reservoir.tanks())
  check("the energized tank takes a fuel sample", tank.pushFluid(energizedName, 250) == 250, energized.tanks())
  check("the energized tank reports its buffer", energized.getEnergyCapacity() > 0, energized.getEnergyCapacity())
  end

  -- The furnace smelts what a computer gave it.
  if furnace then
    check("the furnace takes raw iron", barrel.pushItems(furnaceName, 5) == 4)
    check("the furnace smelts it", eventually(60, function()
      local item = furnace.list()[1]
      return item and item.name == "minecraft:iron_ingot"
    end), furnace.list())
    check("the furnace gives the ingots back", furnace.pushItems(barrelName, 1) == 4)
  end
  if endCore and endCore.size then check("an unformed core has no slots", endCore.size() == 0, endCore.size()) end

  -- Forgeweave's own methods. Absent without them, so each section is skipped after its check above.
  if core.isFormed then
    check("the core is formed", core.isFormed() and core.getTier() == "standard", core.getTier())
    local size = core.getSize()
    check("getSize", size.width == 1 and size.depth == 1 and size.height == 2 and size.capacity == 2304, size)
    local fuel = core.getFuel()
    check("getFuel", fuel.name == "minecraft:lava" and fuel.amount > 0 and fuel.temperature > 0, fuel)
    check("find by smeltery type", peripheral.find("forgeweave:smeltery") ~= nil)
    barrel.pushItems(coreName, 1)
    check("getItems shows progress", eventually(20, function()
      local item = core.getItems()[1]
      return item and item.name == "minecraft:iron_ingot" and item.progress > 0 and item.progress < 1 and not item.stalled
    end), core.getItems())
    check("melted iron lands on top of the lava", eventually(60, function()
      local fluids = core.getFluids()
      if not TANKS then return #fluids == 1 and fluids[1].name == "forgeweave:molten_iron" end -- no lava was pushed
      return #fluids == 2 and fluids[1].name == "minecraft:lava" and fluids[2].name == "forgeweave:molten_iron"
    end), core.getFluids())
    check("an argument too many is harmless", pcall(core.getTier, {}))
  end

  if faucet and faucet.pour then
    local casting = find("forgeweave:casting_table", function(p)
      return p.list()[1] and p ~= table_ and peripheral.getName(p) ~= tableName
    end)
    check("an idle faucet", not faucet.isPouring() and not faucet.stop())
    check("pour starts it", faucet.pour() and faucet.isPouring())
    check("pour again does not stop it", faucet.pour() and faucet.isPouring())
    check("the table cools", eventually(10, function() return casting.getCoolingProgress() ~= nil end), casting.list())
    local cooling = casting.getCoolingProgress()
    check("cooling is between 0 and 1", cooling and cooling >= 0 and cooling <= 1, cooling)
    check("the cast ingot comes out", eventually(30, function() return casting.pushItems(barrelName, 2) == 1 end))
    check("nothing cools afterwards", casting.getCoolingProgress() == nil)
    check("stop ends the next pour", faucet.pour() and faucet.stop() and eventually(5, function() return not faucet.isPouring() end))
  end

  -- A broken floor: no crash, no fluid from a smeltery that is gone, and everything back once repaired.
  -- Not a wall, because a gap in the top wall layer only makes the smeltery one layer shorter.
  local function drainAmount()
    local ok, tanks = pcall(peripheral.call, drainName, "tanks")
    return ok and tanks and tanks[1] and tanks[1].amount or nil
  end
  if TANKS then check("the drain shows the melt", drainAmount() ~= nil, drainAmount()) end
  commands.exec("setblock 68 -60 4 minecraft:air")
  if TANKS then
    check("a broken floor closes the drain", eventually(10, function() return drainAmount() == nil end), drainAmount())
  else
    eventually(10, function() return core.isFormed() == false end)
  end
  if core.isFormed then
    check("a broken floor unforms the core", core.isFormed() == false and core.getSize() == nil and core.getFuel() == nil
      and core.getFluids() == nil and core.getItems() == nil)
    check("an unformed core still knows its tier", core.getTier() == "standard")
  end
  sleep(6) -- longer than the core's 5 s settle window: it has to notice a late repair as well
  commands.exec("setblock 68 -60 4 forgeweave:seared_bricks")
  if TANKS then
    check("a repaired floor reopens the drain", eventually(10, function() return drainAmount() ~= nil end), drainAmount())
  else
    check("a repaired floor forms the core again", eventually(10, function() return core.isFormed() end))
  end

  commands.exec("setblock 68 -59 3 minecraft:air")
  sleep(1)
  if TANKS then check("a broken core closes the drain", drainAmount() == nil, drainAmount()) end
  if core.isFormed then
    local ok, message = pcall(core.isFormed)
    check("calling a removed core is an error or nil, not a crash", not ok or not message, message)
  end
  check("the core block stays gone", commands.exec("execute if block 68 -59 3 minecraft:air"))
end

local ok, message = pcall(main)
if not ok then report("FAIL the script stopped: " .. tostring(message)) end
report("DONE")
out.close()
