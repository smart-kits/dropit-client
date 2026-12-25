#!/bin/sh
# dropit CLI installer: puts one file into ~/.local/bin. No sudo, nothing else is touched.
#
#   curl -fsSL https://dropit.smart-kits.xyz/install.sh | sh
#   curl -fsSL https://raw.githubusercontent.com/smart-kits/dropit-client/main/cli/install.sh | sh
#
# The same script in both places. The program is taken from its GitHub Release and must be the very file the website has:
# when the two differ, or GitHub has no such release, nothing is installed. When GitHub can't be reached, the website's
# file is installed and the last lines say it was not checked against GitHub.
#
# DROPIT_BIN=/some/dir to install somewhere else.
set -eu

SITE="https://dropit.smart-kits.xyz"
RELEASES="https://github.com/smart-kits/dropit-client/releases/download"

say() { echo "$1" >&2; echo "$2" >&2; }
sum() { node -e 'console.log(require("crypto").createHash("sha256").update(require("fs").readFileSync(process.argv[1])).digest("hex"))' "$1"; }

# In a function, called on the last line: a script that arrives cut short does nothing
main() {
  BIN="${DROPIT_BIN:-$HOME/.local/bin}"

  if ! command -v node >/dev/null 2>&1; then
    say "dropit needs Node.js 18 or newer — https://nodejs.org" "dropit 需要 Node.js 18 或更新版本 —— https://nodejs.org"
    exit 1
  fi
  major=$(node -p 'process.versions.node.split(".")[0]')
  if [ "$major" -lt 18 ]; then
    say "dropit needs Node.js 18 or newer (found $(node --version))" "dropit 需要 Node.js 18 或更新版本（当前 $(node --version)）"
    exit 1
  fi

  mkdir -p "$BIN"
  tmp="$BIN/.dropit.$$"
  trap 'rm -f "$tmp"' EXIT

  # "<sha-256> <tag>" of the current version. Both are checked for their form: the tag becomes part of an address
  want=$(curl -fsSL "$SITE/downloads/releases.json" | node -e '
    let s = "";
    process.stdin.on("data", (d) => s += d).on("end", () => {
      const c = JSON.parse(s).cli, h = c.files.dropit;
      if (!/^[0-9a-f]{64}$/.test(h) || !/^cli-\d+\.\d+\.\d+$/.test(c.tag)) process.exit(1);
      console.log(h + " " + c.tag);
    })') || { say "✗ Can't read the current version — nothing was installed. Try again later." "✗ 读不到当前版本 —— 没有安装任何内容。请稍后再试。"; exit 1; }
  tag=${want#* }

  code=$(curl -sSL --connect-timeout 8 --max-time 40 -o "$tmp" -w '%{http_code}' "$RELEASES/$tag/dropit" 2>/dev/null) || code=000
  case "$code" in
    200) from=github ;;
    404)
      say "✗ GitHub has no release named $tag — nothing was installed. Please report it: https://github.com/smart-kits/dropit-client/issues" \
          "✗ GitHub 上没有 $tag 这个版本 —— 没有安装任何内容。请反馈：https://github.com/smart-kits/dropit-client/issues"
      exit 1 ;;
    *) from=site; curl -fsSL "$SITE/downloads/dropit" -o "$tmp" ;;
  esac

  if [ "$(sum "$tmp")" != "${want%% *}" ]; then
    if [ "$from" = github ]; then
      say "✗ The website and GitHub don't have the same file for $tag — nothing was installed. Please report it: https://github.com/smart-kits/dropit-client/issues" \
          "✗ 网站和 GitHub 上的 $tag 不是同一个文件 —— 没有安装任何内容。请反馈：https://github.com/smart-kits/dropit-client/issues"
    else
      say "✗ The download doesn't match its published checksum — nothing was installed. Try again later." "✗ 下载的文件与公布的校验值不一致 —— 没有安装任何内容。请稍后再试。"
    fi
    exit 1
  fi
  chmod +x "$tmp"
  mv "$tmp" "$BIN/dropit"
  trap - EXIT

  if [ "$from" = github ]; then
    echo "✓ Installed $BIN/dropit — $tag (the same file on GitHub and on the website · 已核对：与 GitHub 上的文件一致)"
  else
    echo "✓ Installed $BIN/dropit — $tag"
    echo "  GitHub could not be reached: the file was checked against the website only, not against GitHub."
    echo "  连不上 GitHub：只按网站公布的校验值核对过，没有和 GitHub 上的文件核对。"
    echo "  To check it later / 之后核对：$RELEASES/$tag/dropit"
    echo "  SHA-256: ${want%% *}"
  fi
  case ":$PATH:" in
    *":$BIN:"*) ;;
    *) echo "  Add it to PATH / 加入 PATH：export PATH=\"$BIN:\$PATH\"" ;;
  esac
  echo "  Next / 下一步：dropit pair <pairing code>   ·   first device / 第一台设备：dropit pair"
}

main "$@"
