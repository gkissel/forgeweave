"""Posts to the Forgeweave Discord through webhooks. Standard library only.

  python3 -I scripts/discord/posts.py progress [--date YYYY-MM-DD] [--dry-run]
  python3 -I scripts/discord/posts.py release VERSION [--by-hand] [--dry-run]

`progress` sums up one UTC day of the repository (yesterday by default) and posts nothing on a day
without news. `release` posts docs/releases/VERSION.toml once, after every Minecraft version in that
file is out. docs/releasing.md, "Discord posts", says how to use both.

Reads GITHUB_TOKEN, GITHUB_REPOSITORY and the webhook URLs from the environment. A webhook URL is a
password: no message here ever prints one.
"""
import argparse, collections, datetime, json, os, re, sys, time, tomllib, unicodedata
import urllib.error, urllib.parse, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
COLOR = 0xF0803C
RELEASES_ROLE = "1586225314483146812"  # the Discord role people pick to hear about releases; not a secret
STATUS = "discord/release-post"        # commit status that marks a release as posted
CHANGES_SHOWN, ISSUES_SHOWN = 8, 5
NO_MENTIONS = {"parse": []}


class Stop(Exception):
    """Ends the run with a message for the log."""


def call(method, url, headers, body=None, content_type="application/json", retries=4, sleep=time.sleep):
    """One HTTP request, waiting when told to. Errors carry the status and the reply, never the URL."""
    data = body if isinstance(body, (bytes, type(None))) else json.dumps(body).encode()
    if data is not None:
        headers = {**headers, "Content-Type": content_type}
    for attempt in range(retries):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, data, headers, method=method), timeout=60) as reply:
                text = reply.read()
                return json.loads(text) if text else None
        except urllib.error.HTTPError as e:
            text = e.read().decode("utf-8", "replace")
            if e.code == 429 and attempt + 1 < retries:
                try:
                    wait = float(json.loads(text)["retry_after"])
                except (ValueError, KeyError, TypeError):
                    wait = 5.0
                sleep(min(wait, 60) + 0.5)
                continue
            if e.code >= 500 and method == "GET" and attempt + 1 < retries:
                sleep(2 ** attempt)
                continue
            raise HttpError(e.code, text[:300]) from None
        except (urllib.error.URLError, TimeoutError, ConnectionError) as e:
            if method == "GET" and attempt + 1 < retries:
                sleep(2 ** attempt)
                continue
            raise HttpError(0, type(e).__name__) from None


class HttpError(Stop):
    def __init__(self, status, text):
        super().__init__(f"HTTP {status}: {text}")
        self.status = status


class GitHub:
    def __init__(self, repo, token):
        self.repo = repo
        self.headers = {"Accept": "application/vnd.github+json", "User-Agent": "discord-posts",
                        **({"Authorization": f"Bearer {token}"} if token else {})}

    def get(self, path, **query):
        url = "https://api.github.com" + path + ("?" + urllib.parse.urlencode(query) if query else "")
        return call("GET", url, self.headers)

    def repo_get(self, path, **query):
        return self.get(f"/repos/{self.repo}{path}", **query)

    def search(self, what):
        """Every issue or pull request that matches, up to the 1000 GitHub gives, and the total."""
        items, page = [], 1
        while True:
            reply = self.get("/search/issues", q=f"repo:{self.repo} {what}", per_page=100, page=page)
            items += reply["items"]
            if len(reply["items"]) < 100 or page == 10:
                return items, reply["total_count"]
            page += 1

    def set_status(self, sha, state, description):
        call("POST", f"https://api.github.com/repos/{self.repo}/statuses/{sha}", self.headers,
             {"state": state, "context": STATUS, "description": description})


def send(webhook, payload, image=None):
    """Posts to a webhook and waits for Discord to confirm. `image` is (file name, bytes)."""
    if not re.fullmatch(r"https://(?:\w+\.)?discord\.com/api/webhooks/\d+/[\w-]+", webhook):
        raise Stop("The webhook secret is not a Discord webhook address.")
    headers = {"User-Agent": "DiscordBot (https://discord.com, 1.0)"}
    if image is None:
        return call("POST", webhook + "?wait=true", headers, payload)
    name, data = image
    edge = "----forgeweave-post"
    kind = "image/png" if name.endswith(".png") else "image/jpeg"
    body = b"".join([
        f'--{edge}\r\nContent-Disposition: form-data; name="payload_json"\r\nContent-Type: application/json\r\n\r\n'.encode(),
        json.dumps(payload).encode(),
        f'\r\n--{edge}\r\nContent-Disposition: form-data; name="files[0]"; filename="{name}"\r\nContent-Type: {kind}\r\n\r\n'.encode(),
        data, f"\r\n--{edge}--\r\n".encode()])
    return call("POST", webhook + "?wait=true", headers, body, f"multipart/form-data; boundary={edge}")


# --- the daily summary ---

# A fix is public on GitHub before players have it. A title with one of these words could teach the
# exploit in the meantime, so it only counts in "and N more". The label `security` does the same.
SENSITIVE = re.compile(
    r"exploit|\bdup(?:e|es|ed|ing|licat\w*)\b|vulnerab|securit|\bCVE\b|bypass|infinite|unlimited|for free|free (?:items?|xp|materials?)"
    r"|without (?:paying|spending|cost)|\bcheat|\bgrief|\bpermission|\boperator|\bop\b|\bRCE\b|inject|\btokens?\b|password|leak"
    r"|crash\w* (?:the |a |any )?server|server crash|kick\w* (?:other |every )?player", re.I)
SKIPPED_LABELS = {"content", "dependencies", "duplicate", "invalid"}
SKIPPED_TITLES = re.compile(r"^\s*\[(?:content|research|chore|test|docs|ci)\]", re.I)
GROUPS = {"feat": "New", "fix": "Fixed", "perf": "Faster"}


def plain(title):
    """A title as inert text: no mentions, links, markup, invisible characters or line breaks."""
    text = "".join(" " if c.isspace() else c for c in title if c.isspace() or unicodedata.category(c)[0] != "C")
    text = re.sub(r"\S*(?:://|\bwww\.|discord\.gg|discord(?:app)?\.com)\S*", "(link)", text, flags=re.I)
    text = " ".join(text.split())
    if len(text) > 140:
        text = text[:137].rstrip() + "..."
    text = re.sub(r"([\\*_~`|<>\[\]])", r"\\\1", text)
    return text.replace("@", "@\u200b")  # a zero-width space, so that no name or role can match


def tidy(title):
    """'[Bug]: x' and 'fix(ui)!: x (#12)' become 'X'."""
    text = re.sub(r"^\s*\[[^\]]*\]\s*:?", "", title)
    text = re.sub(r"^\s*[a-z]+(?:\([^)]*\))?!?:\s*", "", text)
    text = re.sub(r"\s*\(#\d+\)\s*$", "", text).strip()
    return text[:1].upper() + text[1:]


def labels(item):
    return {label["name"].lower() for label in item.get("labels", [])}


def wanted(item):
    return not labels(item) & SKIPPED_LABELS and not SKIPPED_TITLES.match(item["title"])


def section(name, items, most):
    """One group: up to `most` titles with their links, then how many were left out."""
    shown = [i for i in items if tidy(i["title"]) and "security" not in labels(i) and not SENSITIVE.search(i["title"])]
    lines = [f"• {plain(tidy(i['title']))} [#{i['number']}](<{i['html_url']}>)" for i in shown[:most]]
    rest = len(items) - len(lines)
    if rest:
        lines.append(f"• and {rest} more" if lines else f"• {rest} not listed")
    return f"**{name}**\n" + "\n".join(lines)


def released(releases, day):
    """'Forgeweave 1.3.4 for NeoForge: Minecraft 1.21.1, 26.2', one line per version and loader."""
    found = collections.defaultdict(list)
    for r in releases:
        tag = re.fullmatch(r"mc([\d.]+)-(fabric-)?v([\w.-]+)", r["tag_name"])
        if tag and not r["draft"] and (r["published_at"] or "").startswith(day):
            found[tag[3], "Fabric" if tag[2] else "NeoForge"].append(tag[1])
    order = lambda version: [int(n) for n in version.split(".") if n]
    return [f"• Forgeweave {plain(mod)} for {loader}: Minecraft {', '.join(sorted(games, key=order))}"
            for (mod, loader), games in sorted(found.items())]


def progress(github, day):
    """The message for one UTC day, or None when there is nothing to tell a player."""
    span = f"{day}T00:00:00Z..{day}T23:59:59Z"
    merged, _ = github.search(f"is:pr is:merged base:master merged:{span}")
    opened, _ = github.search(f"is:issue created:{span}")
    closed, _ = github.search(f"is:issue is:closed reason:completed closed:{span}")
    groups = collections.defaultdict(list)
    for pr in filter(wanted, merged):
        kind = re.match(r"\s*([a-z]+)(?:\([^)]*\))?!?:", pr["title"])
        # Tests, docs and chores change nothing a player sees. Older titles have no type.
        name = GROUPS.get(kind[1]) if kind else "Changed"
        if name:
            groups[name].append(pr)
    closed = [i for i in closed if wanted(i)]
    done = {i["number"] for i in closed}
    # One that was opened and closed on the same day goes under closed only. One turned down is noise.
    opened = [i for i in opened if wanted(i) and i["number"] not in done and i.get("state_reason") not in ("not_planned", "duplicate")]

    parts = []
    out = released(github.repo_get("/releases", per_page=100), day)
    if out:
        parts.append("**Released**\n" + "\n".join(out))
    parts += [section(name, groups[name], CHANGES_SHOWN) for name in ("New", "Changed", "Faster", "Fixed") if groups[name]]
    if opened:
        parts.append(section("Reports and ideas opened", opened, ISSUES_SHOWN))
    if closed:
        parts.append(section("Reports and ideas closed", closed, ISSUES_SHOWN))
    if not parts:
        return None
    text = ""
    for part in parts:  # Discord takes 4096 characters; drop whole lines, never half of one
        for line in ("\n" + part).split("\n") if text else part.split("\n"):
            if len(text) + len(line) + 1 > 4000:
                return message(day, text.rstrip() + "\n• and more on GitHub")
            text += line + "\n"
    return message(day, text.strip())


def message(day, text):
    date = datetime.date.fromisoformat(day)
    return {"embeds": [{"title": f"Progress on {date.day} {date:%B %Y}", "description": text, "color": COLOR,
                        "footer": {"text": "A change reaches your game with the release that has it."}}],
            "allowed_mentions": NO_MENTIONS}


# --- the release post ---

def read_release(version, root=ROOT):
    if not re.fullmatch(r"\d+(?:\.\d+)+(?:-[\w.]+)?", version):
        raise Stop(f"'{version}' is not a Forgeweave version.")
    path = os.path.join(root, "docs", "releases", version + ".toml")
    if not os.path.exists(path):
        return None
    with open(path, "rb") as f:
        data = tomllib.load(f)
    if data["version"] != version:
        raise Stop(f"{version}.toml says it is version {data['version']}.")
    return data


def bullets(lines):
    return "\n".join("• " + line for line in lines)


def release_posts(data, root=ROOT):
    """(English message, Portuguese message or None, image). Fails on anything Discord would refuse."""
    path = os.path.realpath(os.path.join(root, data["image"]))
    if not path.startswith(os.path.realpath(root) + os.sep) or not path.endswith((".png", ".jpg")):
        raise Stop("The image has to be a .png or .jpg in this repository.")
    with open(path, "rb") as f:
        image = ("image" + os.path.splitext(path)[1], f.read())
    if len(image[1]) > 8_000_000:
        raise Stop("The image is over 8 MB.")
    # Links go in the text: Discord ignores buttons from most webhooks.
    links = " · ".join(f"[{link['text']}](<{link['url']}>)" for link in data["link"])
    fields = [{"name": g["name"], "value": bullets(g["lines"])} for g in data["group"]] + [{"name": "Download", "value": links}]
    english = {
        "content": f"<@&{RELEASES_ROLE}>",
        "allowed_mentions": {"parse": [], "roles": [RELEASES_ROLE]},
        "attachments": [{"id": 0, "filename": image[0], "description": data["image_description"]}],
        # Two embeds, because an image always comes last in its own. This puts it under the title.
        "embeds": [{"title": data["title"], "description": data["summary"], "color": COLOR, "image": {"url": "attachment://" + image[0]}},
                   {"color": COLOR, "fields": fields, "footer": {"text": data["footer"]}}]}
    portuguese = None
    if "portuguese" in data:
        pt = data["portuguese"]
        portuguese = {"allowed_mentions": NO_MENTIONS, "embeds": [{
            "title": data["title"], "description": f"{pt['summary']}\n\n{bullets(pt['lines'])}\n\n{links}", "color": COLOR,
            "footer": {"text": pt["footer"]}}]}
    for post in filter(None, (english, portuguese)):
        size = 0
        for e in post["embeds"]:
            size += sum(len(e.get(k, "")) for k in ("title", "description")) + len(e.get("footer", {}).get("text", ""))
            for f in e.get("fields", []):
                size += len(f["name"]) + len(f["value"])
                if len(f["value"]) > 1024:
                    raise Stop(f"The group {f['name']} has {len(f['value'])} characters. Discord takes 1024.")
        if size > 6000 or len(post["embeds"][0]["description"]) > 4096:
            raise Stop(f"The post has {size} characters. Discord takes 6000.")
    if not data["minecraft"]:
        raise Stop("The release file names no Minecraft version.")
    return english, portuguese, image


def missing(github, data, by_hand):
    """Tags of this release that are not out. A release counts when its Release run also succeeded,
    because Modrinth and CurseForge come after GitHub in that run."""
    late = []
    for game in data["minecraft"]:
        tag = f"mc{game}-v{data['version']}"
        try:
            github.repo_get(f"/releases/tags/{tag}")
        except HttpError as e:
            if e.status != 404:
                raise
            late.append(tag)
            continue
        if not by_hand:
            runs = github.repo_get("/actions/workflows/release.yml/runs", branch=tag, event="push", per_page=1)["workflow_runs"]
            if not runs or runs[0]["conclusion"] != "success":
                late.append(tag)
    return late


def release(github, version, webhook, webhook_pt, by_hand, dry_run):
    data = read_release(version)
    if data is None:
        return f"There is no docs/releases/{version}.toml on master, so nothing was posted."
    english, portuguese, image = release_posts(data)
    late = missing(github, data, by_hand)
    if dry_run:
        print(json.dumps([english, portuguese], ensure_ascii=False, indent=2))
        return f"Dry run, nothing was posted. Not out yet: {', '.join(late) or 'none'}."
    if late:
        return f"Waiting for {', '.join(late)}."
    if not webhook:
        return "::warning::DISCORD_RELEASES_WEBHOOK is not set, so nothing was posted."
    sha = github.repo_get(f"/commits/mc{data['minecraft'][0]}-v{version}")["sha"]
    seen = [s for s in github.repo_get(f"/commits/{sha}/statuses", per_page=100) if s["context"] == STATUS]
    if seen and seen[0]["state"] == "success":
        return f"{version} was posted before."
    if seen and seen[0]["state"] == "pending":
        raise Stop(f"An earlier run stopped while posting {version}. Look in the releases channel. If the post is not there, "
                   f"set the commit status {STATUS} of {sha} to failure and run this again.")
    # Marked first: a run that dies in the middle then stops the next one instead of posting twice.
    github.set_status(sha, "pending", f"Posting {version}")
    try:
        send(webhook, english, image)
    except HttpError as e:
        if 400 <= e.status < 500:  # Discord refused it, so it is certain that nothing was posted
            github.set_status(sha, "failure", f"Discord refused {version}")
        raise
    github.set_status(sha, "success", f"Posted {version}")
    if portuguese and webhook_pt:
        send(webhook_pt, portuguese)
    return f"Posted {version}."


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    p = commands.add_parser("progress")
    p.add_argument("--date", default="")
    r = commands.add_parser("release")
    r.add_argument("version")
    r.add_argument("--by-hand", action="store_true", help="do not ask for a successful Release run per tag")
    for c in (p, r):
        c.add_argument("--dry-run", action="store_true")
    args = parser.parse_args(argv)
    github = GitHub(os.environ.get("GITHUB_REPOSITORY", "gkissel/forgeweave"), os.environ.get("GITHUB_TOKEN"))
    try:
        if args.command == "release":
            print(release(github, args.version, os.environ.get("DISCORD_RELEASES_WEBHOOK"),
                          os.environ.get("DISCORD_RELEASES_PT_WEBHOOK"), args.by_hand, args.dry_run))
            return 0
        day = args.date or str(datetime.datetime.now(datetime.timezone.utc).date() - datetime.timedelta(days=1))
        datetime.date.fromisoformat(day)
        payload = progress(github, day)
        if payload is None:
            print(f"No news on {day}, so nothing was posted.")
        elif args.dry_run:
            print(payload["embeds"][0]["title"], payload["embeds"][0]["description"], "Dry run, nothing was posted.", sep="\n\n")
        elif not os.environ.get("DISCORD_PROGRESS_WEBHOOK"):
            print("::warning::DISCORD_PROGRESS_WEBHOOK is not set, so nothing was posted.")
        else:
            send(os.environ["DISCORD_PROGRESS_WEBHOOK"], payload)
            print(f"Posted the summary of {day}.")
        return 0
    except (Stop, ValueError) as e:
        print(f"::error::{e}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
