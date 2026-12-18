-- The turtle in g14's rig: it faces an unformed Nether Core and holds a diamond pickaxe and a Forgeweave one.
local out = fs.open("result.txt", "w")
local function report(line) out.writeLine(line) out.flush() end
local function check(name, ok, detail)
  report((ok and "PASS " or "FAIL ") .. name .. " (" .. tostring(detail) .. ")")
end

local function main()
  sleep(1)
  local tier = peripheral.call("front", "getTier")
  check("a turtle reads the core it faces", tier == "nether", tier)
  local size = peripheral.call("front", "getSize")
  check("an unformed core has no size", size == nil, size)

  turtle.select(2)
  local ok, reason = turtle.equipLeft()
  check("a Forgeweave pickaxe is refused as a turtle upgrade", not ok, reason)
  check("and stays in the turtle", turtle.getItemCount(2) == 1, turtle.getItemCount(2))
  turtle.select(1)
  ok, reason = turtle.equipLeft()
  check("a diamond pickaxe is accepted", ok, reason)
end

local ok, message = pcall(main)
if not ok then report("FAIL the script stopped: " .. tostring(message)) end
report("DONE")
out.close()
