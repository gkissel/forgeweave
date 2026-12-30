"""Self-check for posts.py: python3 -I scripts/discord/test_posts.py (no network, no secrets)."""
import contextlib, glob, importlib.util, io, json, os, re, sys, tempfile, unittest, urllib.error
from unittest import mock

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("posts", os.path.join(HERE, "posts.py"))
posts = importlib.util.module_from_spec(spec)
spec.loader.exec_module(posts)
DAY, HOOK = "2026-01-02", "https://discord.com/api/webhooks/1/SECRET"
GAMES = ["1.21.1", "26.1.2", "26.2", "26.3", "26.4.1"]


def item(number, title, *names, **more):
    return {"number": number, "title": title, "html_url": f"https://github.com/o/r/pull/{number}",
            "labels": [{"name": n} for n in names], **more}


class FakeGitHub:
    def __init__(self, merged=(), opened=(), closed=(), releases=(), out=(), failed=()):
        self.found = {"is:pr": merged, "created:": opened, "is:closed": closed}
        self.releases, self.out, self.failed, self.statuses, self.queries = list(releases), set(out), set(failed), [], []

    def search(self, what):
        self.queries.append(what)
        items = next(v for k, v in self.found.items() if k in what)
        return list(items), len(items)

    def repo_get(self, path, **query):
        if path == "/releases":
            return self.releases
        if path.startswith("/releases/tags/"):
            if path.rsplit("/", 1)[1] not in self.out:
                raise posts.HttpError(404, "Not Found")
            return {}
        if path.endswith("/runs"):
            return {"workflow_runs": [{"conclusion": "failure" if query["branch"] in self.failed else "success"}]}
        if path.endswith("/statuses"):
            return self.statuses
        return {"sha": "abc"}

    def set_status(self, sha, state, description):
        self.statuses.insert(0, {"context": posts.STATUS, "state": state})


def text(payload):
    return payload["embeds"][0]["description"]


class Progress(unittest.TestCase):
    def test_a_day_without_news_posts_nothing(self):
        quiet = FakeGitHub(merged=[item(1, "docs: a"), item(2, "test: b"), item(3, "chore(deps): c")],
                           opened=[item(4, "[Content]: film a reel", "content"), item(5, "x", state_reason="not_planned")])
        self.assertIsNone(posts.progress(quiet, DAY))

    def test_groups(self):
        releases = [{"tag_name": f"mc{g}-v1.4.0", "draft": False, "published_at": DAY + "T01:00:00Z"} for g in reversed(GAMES)]
        releases += [{"tag_name": "mc26.2-fabric-v1.4.0-beta.1", "draft": False, "published_at": DAY + "T01:00:00Z"},
                     {"tag_name": "mc26.2-v1.3.9", "draft": False, "published_at": "2026-01-01T01:00:00Z"},
                     {"tag_name": "mc26.2-v9.9.9", "draft": True, "published_at": None}]
        both = item(7, "[Bug]: arrows vanish", state_reason="completed")
        got = text(posts.progress(FakeGitHub([item(1, "feat: blue slime (#1)"), item(2, "fix(book): a typo"), item(3, "Add jerky")],
                                             [both, item(8, "[Feature]: yoyos")], [both], releases), DAY))
        self.assertIn("• Forgeweave 1.4.0 for NeoForge: Minecraft 1.21.1, 26.1.2, 26.2, 26.3, 26.4.1\n", got)
        self.assertIn("• Forgeweave 1.4.0-beta.1 for Fabric: Minecraft 26.2\n", got)
        self.assertNotIn("1.3.9", got); self.assertNotIn("9.9.9", got)
        self.assertIn("**New · Novidades**\n• Blue slime [#1](<https://github.com/o/r/pull/1>)", got)
        self.assertIn("**Changed · Mudanças**\n• Add jerky", got); self.assertIn("**Fixed · Correções**\n• A typo", got)
        self.assertIn("abertos**\n• Yoyos", got); self.assertEqual(got.count("Arrows vanish"), 1)
        self.assertNotIn("\n\n\n", got)

    def test_exploits_are_counted_but_not_told(self):
        secret = ["fix: stop a dupe with the Part Chest", "fix: ingots could be duplicated in a faucet", "fix: players could get infinite ingots",
                  "fix: security hole in the planner code", "fix: a packet could crash the server", "fix: bypass of the config permission",
                  "fix: craft parts without paying"]
        got = text(posts.progress(FakeGitHub([item(n, t) for n, t in enumerate(secret)] + [item(50, "fix: plain words", "security"), item(51, "fix: a shadow")]), DAY))
        self.assertEqual(got, "**Fixed · Correções**\n• A shadow [#51](<https://github.com/o/r/pull/51>)\n• and 8 more · e mais 8")
        only = text(posts.progress(FakeGitHub(opened=[item(1, "[Bug]: dupe glitch"), item(2, "[Bug]:")]), DAY))
        self.assertEqual(only, "**Reports and ideas opened · Relatos e ideias abertos**\n• 2 not listed · 2 fora da lista")

    def test_a_strangers_title_is_inert(self):
        nasty = "[Bug]: @everyone <@123> <@&9> <#5>\n# big **b** `c` ||s|| [x](https://evil.test) www.evil.test discord.gg/abc \u202egnp\u200b"
        payload = posts.progress(FakeGitHub(opened=[item(1, nasty)]), DAY)
        got = text(payload).split("\n")[1]
        self.assertEqual(payload["allowed_mentions"], {"parse": []})
        self.assertNotIn("@everyone", got); self.assertNotIn("evil", got); self.assertNotIn("discord.gg", got); self.assertNotIn("\u202e", got)
        self.assertEqual(re.findall(r"(?<!\\)[*`|<>\[\]]", got.rsplit(" [#1](", 1)[0]), [])
        self.assertEqual(len(text(payload).split("\n")), 2)
        self.assertLess(len(posts.plain("word " * 200)), 150)

    def test_stays_inside_the_limit(self):
        many = [item(n, "feat: " + "*" * 130) for n in range(500)]
        payload = posts.progress(FakeGitHub(many, [item(n, "\\" * 200) for n in range(500)], [item(n + 900, "_" * 200) for n in range(500)]), DAY)
        self.assertLessEqual(len(text(payload)), 4096)
        few = text(posts.progress(FakeGitHub([item(n, f"feat: a{n}") for n in range(20)]), DAY))
        self.assertTrue(few.endswith("• and 12 more · e mais 12"))

    def test_a_late_start_still_sums_up_the_day_before(self):
        # GitHub started the 00:37 UTC run at 07:13 UTC once, after midnight in Brazil.
        class Clock(posts.datetime.datetime):
            @classmethod
            def now(cls, tz=None): return cls(2026, 1, 3, 23, 59, tzinfo=tz)
        asked = []
        with mock.patch.object(posts.datetime, "datetime", Clock), mock.patch.object(posts, "progress", lambda g, day: asked.append(day)), \
                contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(posts.main(["progress", "--date="]), 0)
        self.assertEqual(asked, [DAY])

    def test_only_master_and_only_that_day(self):
        fake = FakeGitHub(); posts.progress(fake, DAY)
        self.assertTrue(all(f"{DAY}T00:00:00Z..{DAY}T23:59:59Z" in q for q in fake.queries)); self.assertIn("base:master", fake.queries[0])


class Release(unittest.TestCase):
    def setUp(self):
        self.root = tempfile.mkdtemp(); self.addCleanup(__import__("shutil").rmtree, self.root)
        os.makedirs(self.root + "/docs/releases")
        with open(os.path.join(posts.ROOT, "docs/releases/TEMPLATE.toml"), encoding="utf-8") as f:
            self.toml = f.read().replace("0.0.0", "1.4.0").replace("docs/launch/modpage/assets/banner.png", "a.png")
        self.write(self.toml)
        with open(self.root + "/a.png", "wb") as f: f.write(b"png")
        self.sent = []
        for name, value in (("send", self.send), ("read_release", lambda v, read=posts.read_release: read(v, self.root)),
                            ("release_post", lambda d, make=posts.release_post: make(d, self.root))):
            p = mock.patch.object(posts, name, value); p.start(); self.addCleanup(p.stop)
        self.error = None

    def write(self, content):
        with open(self.root + "/docs/releases/1.4.0.toml", "w", encoding="utf-8") as f: f.write(content)

    def send(self, webhook, payload, image=None):
        if self.error: raise self.error
        self.sent.append((webhook, payload, image))

    def run_it(self, fake, version="1.4.0", hook=HOOK, by_hand=False, dry=False):
        with contextlib.redirect_stdout(io.StringIO()): return posts.release(fake, version, hook, by_hand, dry)

    def test_posts_once_after_the_last_version(self):
        fake = FakeGitHub()
        for n, game in enumerate(GAMES):
            self.assertEqual(len(self.sent), 0, game)
            fake.out.add(f"mc{game}-v1.4.0"); self.run_it(fake)
        self.assertEqual(len(self.sent), 1)
        self.assertIn("posted before", self.run_it(fake)); self.assertEqual(len(self.sent), 1)
        payload = self.sent[0][1]
        self.assertEqual(payload["allowed_mentions"], {"parse": [], "roles": [posts.RELEASES_ROLE]})
        self.assertIn("modrinth.com", payload["embeds"][1]["fields"][-1]["value"])

    def test_waits_for_a_run_that_failed(self):
        fake = FakeGitHub(out=[f"mc{g}-v1.4.0" for g in GAMES], failed=["mc26.2-v1.4.0"])
        self.assertEqual(self.run_it(fake), "Waiting for mc26.2-v1.4.0."); self.assertEqual(self.sent, [])
        self.run_it(fake, by_hand=True); self.assertEqual(len(self.sent), 1)

    def test_no_file_no_secret_or_dry_run_posts_nothing(self):
        fake = FakeGitHub(out=[f"mc{g}-v1.4.0" for g in GAMES])
        self.assertIn("no docs/releases/1.5.0.toml", self.run_it(fake, "1.5.0"))
        self.assertIn("not set", self.run_it(fake, hook="")); self.assertIn("Dry run", self.run_it(fake, dry=True))
        self.assertEqual((self.sent, fake.statuses), ([], []))
        self.assertRaises(posts.Stop, self.run_it, fake, "../../x")

    def test_a_refusal_can_be_tried_again_and_a_lost_answer_can_not(self):
        fake = FakeGitHub(out=[f"mc{g}-v1.4.0" for g in GAMES])
        self.error = posts.HttpError(400, "bad"); self.assertRaises(posts.HttpError, self.run_it, fake)
        self.error = posts.HttpError(0, "TimeoutError"); self.assertRaises(posts.HttpError, self.run_it, fake)
        self.error = None
        with self.assertRaisesRegex(posts.Stop, "Look in the releases channel"): self.run_it(fake)
        self.assertEqual(self.sent, [])

    def test_both_languages_in_one_post(self):
        fake = FakeGitHub(out=[f"mc{g}-v1.4.0" for g in GAMES]); self.run_it(fake)
        self.assertEqual(len(self.sent), 1); embeds = self.sent[0][1]["embeds"]
        self.assertEqual([e["title"] for e in embeds], ["Forgeweave 1.4.0", "🇺🇸 English", "🇧🇷 Português"])
        self.assertEqual(len(embeds[1]["fields"]), len(embeds[2]["fields"]))
        self.assertIn("Uma linha", embeds[0]["description"]); self.assertEqual(embeds[2]["fields"][-1]["name"], "Baixar")

    def test_a_file_discord_would_refuse(self):
        self.write(self.toml.replace('"Something new"', '"' + "x" * 1100 + '"')); self.assertRaises(posts.Stop, self.run_it, FakeGitHub())
        self.write(self.toml.replace('"a.png"', '"../a.png"')); self.assertRaises(posts.Stop, self.run_it, FakeGitHub())
        self.write(self.toml[:self.toml.index("[portuguese]")]); self.assertRaisesRegex(posts.Stop, "both languages", self.run_it, FakeGitHub())
        long = '"' + "x" * 900 + '"'
        self.write(re.sub(r'"(?:Something|Algo)[^"]*"', long, self.toml)); self.assertRaisesRegex(posts.Stop, "two languages", self.run_it, FakeGitHub())


class Files(unittest.TestCase):
    def test_every_release_file_makes_a_post(self):
        for path in glob.glob(os.path.join(posts.ROOT, "docs/releases/*.toml")):
            name = os.path.basename(path)[:-5]
            with self.subTest(name), open(path, "rb") as f:
                data = posts.tomllib.load(f); posts.release_post(data)
                if name != "TEMPLATE": self.assertEqual(data["version"], name)


class Http(unittest.TestCase):
    def test_waits_for_the_rate_limit_and_never_repeats_a_lost_post(self):
        def fail(code, body): return urllib.error.HTTPError(HOOK, code, "x", {}, io.BytesIO(body))
        ok = io.BytesIO(b'{"id": "1"}'); slept = []
        with mock.patch("urllib.request.urlopen", side_effect=[fail(429, b'{"retry_after": 2}'), ok]):
            self.assertEqual(posts.call("POST", HOOK, {}, {}, sleep=slept.append), {"id": "1"})
        self.assertEqual(slept, [2.5])
        with mock.patch("urllib.request.urlopen", side_effect=urllib.error.URLError(HOOK)) as opened:
            with self.assertRaises(posts.HttpError) as e: posts.send(HOOK, {})
        self.assertEqual(opened.call_count, 1); self.assertNotIn("SECRET", str(e.exception))
        with self.assertRaises(posts.Stop) as e: posts.send("https://evil.test/SECRET", {})
        self.assertNotIn("SECRET", str(e.exception))


if __name__ == "__main__":
    unittest.main()
