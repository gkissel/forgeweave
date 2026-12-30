package play;

/** The scripts by name. */
final class Scripts {
    static void run(Bot bot, String name) throws Exception {
        switch (name) {
            case "loop" -> new Survival(bot).loop();
            case "guest" -> new Survival(bot).guest();
            case "after-restart" -> new Survival(bot).afterRestart();
            case "deaths" -> new Deaths(bot).run();
            case "shaders" -> new Shaders(bot).run();
            case "recast" -> new Recast(bot).run();
            case "looks" -> new Looks(bot).run();
            case "modpack" -> new Modpack(bot).run();
            case "pages" -> new Pages(bot).run();
            case "bricks" -> new Bricks(bot).run();
            case "news" -> new News(bot).run();
            case "reads" -> new Reads(bot).run();
            case "upgrade-before" -> new Upgrade(bot).before();
            case "upgrade-after" -> new Upgrade(bot).after();
            case "frames" -> new Frames(bot).run();
            default -> throw new IllegalArgumentException("no script " + name);
        }
    }

    private Scripts() {}
}
