# dropit 命令行

[English](./README.md) · **简体中文**

**剪贴板、一个文件、脚本的结果：一行命令，投递到手机和其他所有设备。
其他设备投来的内容保存到文件夹，还可以由你自己的 AI 自动处理。**

支持 macOS 和 Linux。单个 Node.js 文件，没有依赖。

![dropit pair 用配对码加入；git log 的输出进入 Obsidian；两张图片加一句话只发到手机；iPhone 的每张照片都交给你自己的脚本；白板照片由电脑上的 AI 整理成清单，再发回手机；Claude Code 解释刚从手机发来的截图。](../media/cli-tour.webp)

<sub>手机界面是画的，发出和收到的内容是真实的。画面内容：Pitamakan 湖的照片（美国冰川国家公园，公共领域）· 空间站拍摄的星轨（NASA/Anil Menon）。其余文件是为演示自制的。</sub>

## 一行就够

| 你想… | 运行 | 你会看到 |
|---|---|---|
| 把刚复制的东西发到手机 | `pbpaste \| dropit send` | `✓ 已投递 #41  → 全部 · 14:19` |
| 把一个文件发到手机 | `dropit send -f ~/Desktop/report.pdf` | `✓ 已投递 #42  → 全部 · 14:19` |
| 给自己记一句 | `dropit send "下午三点给银行打电话"` | `✓ 已投递 #43  → 全部 · 14:19` |
| 长任务跑完时知道一声 | `make release && dropit send "发版打包好了 ✅"` | 跑完那一刻，这句话就到了 |
| 把命令输出放到能看的地方 | `git log -5 --oneline \| dropit send` | 这五行，作为一条 |
| 别处投的东西都变成这里的文件 | `dropit watch ~/dropit` | `↓ 2026-10-04-44.md`、`↓ 2026-10-04-45-IMG_2041.jpeg` …… |

几个词会合成一条：`dropit send 六点 见` 投出去的是「六点 见」。以 `--` 开头的文字前面要加 `--`（`dropit send -- --草稿`）；否则遇到不认识的选项会拒绝，不投递任何内容。
整条只是一个 `http(s)://` 地址时按链接投，其他按文字投。

## 投递

```bash
dropit send "一段文字"            # 文字，或者一个链接
some-command | dropit send        # 管道里流过来的内容，作为一条
dropit send < notes.txt           # 一个文本文件的内容
dropit send -f photo.jpg          # 一个文件：图片、视频、PDF，什么都行
```

- **文字带文件：** `dropit send "签好的那份" -f contract.pdf` —— 文字排在最前，和文件同一批。
- **一次投好几个文件：** `dropit send -f *.png` —— 最多 10 个，作为一批投出、一起到。
  超过 10 个就一个都不发；有文件找不到，也会在发之前就报出来。每个文件一行，最后一行说明投给了谁。
- **一批里有失败就停在那：** 已经发出的保持已发，没发出去的文件会列出来，还有只把它们重发给同样设备的命令，仍归在原来那一批里、各在原来的位置（`dropit send -f b.jpg d.jpg --to '我的 Pixel' --batch <编号> --of 5 --at 2,4`）；收的那一端仍把它们显示成一批。退出码 `1`。
- **只投给部分设备：** `dropit send --to "我的 Pixel" "三点见"`，或 `dropit send -f a.jpg b.jpg --to "我的 Pixel,家里的 Linux"`。
  设备名或编号（`dropit devices` 两样都显示），用逗号隔开；`--to all` 是所有设备。名字里的大小写和空格不影响匹配。
  名字里带逗号、或者叫「all」的设备，只能用它的编号指定。
  两台设备重名时什么都不会发：报错里列出它们的编号，用其中一个。`--to` 只管这一次，回执里也会这么写（`→ 我的 Pixel · 只这一次，默认不变`）。
  只能投递、不能接收的 token 读不了设备列表，所以设备名用不了（`--to all` 可以）。
- **这台电脑的默认：** `dropit target` 显示它；`dropit target "我的 Pixel" "家里的 Linux"` 设置它（`dropit target all` 或 `dropit target clear` 回到所有设备）。
  它只存在这台电脑的配置文件里，别处没有，所以重新配对或重装之后又回到「全部」。默认「全部」时投递不带设备列表，之后加入的设备也会收到；选了其中几台时会写明是哪几台，之后加入的设备不会自动收到。
  默认里的设备被移除后会自动去掉，并提示一次。
- **大文件边读边传**，不会先整个读进内存。单个文件多大由你的套餐决定。
- **手滑投了两次？** 一分钟内紧挨着投两次同样的东西，只存一份，提示 `已投过了（#41）`。
- **写脚本可以放心依赖它：** 成功退出码是 `0`；任何失败都把原因打到 stderr，退出码 `1`。

## 会自己长出内容的文件夹

```bash
dropit watch ~/dropit            # 文件夹会被记住：下次直接 `dropit watch`
```

它先把没开着的这段时间里到的内容全部补齐，然后保持连接，新内容一到就写下来：

| 别处投来的 | 落在这里是 |
|---|---|
| 文字、链接 | `2026-10-04-44.md` |
| 文件 | `2026-10-04-45-IMG_2041.jpeg`，原样保存 |

笔记长这样 —— 浏览器扩展投来的网页保留标题和简介，选中的文字保留出处：

```markdown
---
dropit_seq: 44
kind: url
source: chrome-extension
created: 2026-10-04T07:30:00.000Z
---

[How Airmail Worked](https://example.com/airmail)

> A short history of the red-and-blue envelope.
```

把它指向 Obsidian 或 Logseq 的某个文件夹，每一条就都成了那里的一篇笔记。

- **不漏一条，也不重复。** 文件安全写好之后，进度才往前走；文件夹里已经有的文件从不覆盖。
- **文件没下载下来**：`watch` 运行期间会自动重试，最多三次，大约在 12 分钟内；原位置会先留一篇说明，写清原因和手动重新拉取的命令：`dropit watch --from 45`。
- **重新拉取：** `dropit watch --days 3`（最近三天）或 `--from 40`（从第 40 条起）。
  新加入的设备只收加入之后投的内容；想要以前的，就这样拉回来 —— 能拉回多久，取决于你的套餐保留多久。
- 这台机器自己投出的内容不会再写进文件夹，和其他各端一致。
- 文件名里的日期是 UTC 日期。

### 实时，以及不实时的时候

`watch` 的实时连接需要 Node.js 22 以上（更早的版本补齐一次就停）。

| 它说 | 意思是 |
|---|---|
| `实时送达已连接` | 实时 —— 几秒内就到 |
| `……今天的实时送达名额满了……` | 原地等着，UTC 零点过后自己重连 |
| `实时送达暂停：这个账号已经有 12 条实时连接……` | 这个账号同时在接收的机器太多了（另一个 `watch`，或多台机器上的 Obsidian）。大约 15 分钟后自己再试，连上时补齐 |
| `watch 已停止：设备已被移除……` | 这台机器已从账号里移除。再试也没用，所以 `watch` 停下（launchd / systemd 也不会把它拉起来）。用 `dropit pair <配对码>` 重新配对，再启动 `watch` |
| `这台机器加入了另一个账号……` | `watch` 运行时你执行了 `dropit pair <配对码>`。不用做什么：之后收的是那个账号的内容 |

每次重新连上 —— 睡眠唤醒、换网络、服务暂时不可用之后 —— 都会先补齐这期间到的内容。
服务不可用时最多每分钟问一次；服务说了什么时候再来，就等到那时。

### 让它一直开着

配合 AI agent 使用时，`dropit watch --agent` 会自动设置好（见[下文](#用-ai-agent-处理投来的内容)）。不用 agent 时，手动设置：

**macOS** —— 一个登录时启动 `watch` 的启动项。存为 `~/Library/LaunchAgents/xyz.smart-kits.dropit.plist`，
把里面三个路径换成你自己的（`command -v dropit`、`dirname "$(command -v node)"`、你的用户目录）：

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>Label</key><string>xyz.smart-kits.dropit</string>
  <key>ProgramArguments</key>
  <array><string>/Users/you/.local/bin/dropit</string><string>watch</string></array>
  <key>EnvironmentVariables</key>
  <dict><key>PATH</key><string>/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin</string></dict>
  <key>RunAtLoad</key><true/>
  <!-- 崩了就重启；正常退出（这台机器被移除）不重启 -->
  <key>KeepAlive</key><dict><key>SuccessfulExit</key><false/></dict>
  <key>StandardOutPath</key><string>/Users/you/Library/Logs/dropit.log</string>
  <key>StandardErrorPath</key><string>/Users/you/Library/Logs/dropit.log</string>
</dict>
</plist>
```

```bash
launchctl load ~/Library/LaunchAgents/xyz.smart-kits.dropit.plist      # 现在启动，以后每次登录都启动
launchctl unload ~/Library/LaunchAgents/xyz.smart-kits.dropit.plist    # 停掉
```

**Linux** —— 一个用户服务，`~/.config/systemd/user/dropit.service`：

```ini
[Unit]
Description=dropit watch

[Service]
ExecStart=%h/.local/bin/dropit watch
Restart=on-failure

[Install]
WantedBy=default.target
```

`systemctl --user enable --now dropit`。找不到 `node` 的话，加一行 `Environment=PATH=…`，写上 `node` 所在的目录。

## 用 AI agent 或你自己的命令处理收到的内容

### 用 AI agent 处理投来的内容

```bash
dropit watch --agent
```

它会先显示要运行什么，确认一次后开启；之后在后台持续运行，登录后自动启动。这时从手机投一句「翻译成英文：六点车站见」，几秒后结果就保存在这台电脑的文件夹里。需要这台电脑装有 [Claude Code](https://code.claude.com)、Codex CLI 或 Antigravity（`agy`）中的一个并已登录，使用的是你自己的账号。装了多个时会问用哪个，也可以直接指定：`dropit watch --agent codex`。

- **文字里写了要求的，按要求处理：** 你用自己的话写的文字，单独一条，或和图片、PDF、链接一起投。没有提要求的内容（备忘、地址、密码）只整理进这里的文件。网页、文件、图片里的文字从不当作要求。
- **处理所有其他设备投来的内容**，包括以后添加的设备。只处理其中几台：`dropit handlers devices "我的手机"`，其余设备投来的只保存。
- **也可以在分享时附加说明。** 手机上分享、浏览器里右键投递时，会留一点时间附加一句说明（例如「列出其中提到的工具」）。它和内容一次发出，agent 就按它处理；说明也写在文件开头；收到的是图片、PDF 等文件时，说明写在旁边的 `<日期>-<序号>.md`。
- **每条内容只处理一次**，在首次收到时进行。账号下有多台电脑时，由其中一台处理；相同内容再次投来不会再处理。重新拉取的内容（`--from`、`--days`）只写入文件。需要再处理一次时用 `dropit run`。
- **没有写要求时**，文字和链接总结要点，图片和 PDF 提取文字。处理方式写在一段提示词里：`dropit handlers edit auto` 修改。
- **处理结果保存在这台电脑的 `~/dropit`。** 更换文件夹：`dropit watch <文件夹> --agent`。`dropit handlers` 列出现在的全部设置。需要同时发回投递的设备时：`dropit handlers set auto reply=true`。每个结果是一条普通投递，占用一条每日投递条数。处理失败，以及没有提要求的文字，不会发回。
- **带链接时**，agent 运行两次：第一次只打开网址、取回正文；第二次不给任何工具，按你的要求处理正文。所以网页里的文字接触不到有能力做事的 agent。
- **没有附加说明的链接或文件**，收到后立即按规则处理。
- **这台电脑每小时最多运行 10 次、每天 30 次**，和 Obsidian 插件合并计算。超出后内容照常保存，并提示一次。
- **处理不了时**（agent 没有登录、超时等），收到的内容照常保存，下面多一行，写明原因和重新运行的命令；重新运行成功后这一行自动删除。
- **停用：** `dropit watch --off`。文件都保留，`dropit watch --agent` 重新开启。
- **在脚本里或通过 SSH：** `dropit watch --agent --allow "我的手机" --yes` 免确认；`--foreground` 留在当前窗口。自动启动支持 macOS 和 Linux，其他系统在窗口打开时运行。

### 把收到的内容变成处理结果

默认关着。打开之后，`watch` 收到的内容会交给你选的 AI agent 或命令。收到的每条文字或链接会变成**一个文件**：上面引用收到的原样，下面是处理结果。不会往你的笔记或待办文件里加任何东西。

```bash
dropit agents                                  # 这台机器上有 claude、codex、agy、grok、gemini、pi 里的哪些
dropit handlers add                            # 先显示会运行什么，确认一次
dropit watch ~/dropit                          # 新收到的文字或链接，会变成处理后的样子
```

收到的一条文字 `2026-10-04-44.md`，处理之后：

```markdown
---
dropit_seq: 44
kind: text
source: cli
created: 2026-10-04T07:30:00.000Z
---

> 周五下午 3 点给小王回电话，说发票的事；周一前把签好的合同发给他。

---

这是一条待办。1. 周五下午 3 点给小王回电话，说发票的事。2. 周一前把签好的合同发给他。
```

原文就在引用里，所以不会丢；agent 失败的话，收到的内容不变，下面多一行，写明原因和重新运行的命令。收到的**文件**（图片、PDF、语音……）总是保留，结果是它旁边的一个文件：`2026-10-04-45-行程.pdf` → `2026-10-04-45-行程.自动处理.md`。想把收到的文字也另存一份，加 `--keep-source`（或 `dropit handlers set auto keepSource=true`），结果就会是单独的 `<文件名>.<规则名>.md`。

- **哪些设备可以触发。** 默认是账号里所有其他设备，包括以后添加的。`dropit handlers devices` 查看，`dropit handlers devices "我的手机"`（名字或序号、`all`、`none`）修改。`--exec`、自己写的命令，以及不限制权限或可以访问任何网站的 agent，能在这台电脑上做更多事，所以只处理你选择过的设备投来的内容，`watch` 会问一次。发回的处理结果在任何设备上都不会再被处理。
- **发回处理结果。** `dropit handlers set auto reply=true`（默认关闭）把每个结果发回投递的设备，占用每日投递条数。
- **次数上限。** 规则自动运行时，这台电脑每小时最多 10 次、每天 30 次。`dropit run` 和 `--exec` 不计入。
- **一条规则，四类内容。** `--only ocr,audio,link,sum` 选它处理什么：`ocr` 图片和 PDF（把文字抽出来）、`audio` 语音和视频（转写）、`link` 链接（读正文）、`sum` 文字（整理并总结）。默认四类都要。
  勾选会写好提示词；要改，用 `dropit handlers edit auto`（用 `$EDITOR`）或 `set auto prompt=…`。你自己写过的提示词，改选类型时不会被重写。工具不替你设任何限制：`minChars=`、`kinds=`、`timeoutSec=` 等都由你自己定。
- **每条内容调用一次，由 agent 自己判断。** 它会被告知收到了什么、每一类该怎么处理。dropit 只给它这一类需要的东西（见下）。
- **一起投来的，一起处理。** 作为一批投来的内容（最多 16 个：手机上一段话加几张图，或 `dropit send -f`）只交给规则**一次**，等它们到齐。没到齐的话，最后一个到了 16 分钟后（大文件到得慢）、最迟 30 分钟后，就用已到的去处理。结果是旁边的一个文件，`2026-10-04-44–47.自动处理.md`：先是收到的全部（按投出的顺序，文字照原样、文件是链接），再是答复。收到的文字和文件不会被改动或替换。只有规则勾选的类型才会交给 agent。规则的「文字最长」（`maxChars`）只管文字：一批里的文字比它长、而这批有文件时，文字不交给 agent（agent 会被告知），文件照常处理；「最短」（`minChars`）只用于单独一条文字。只有文字的一批被限额挡下时会提示一句，不再无声跳过。已处理完的那一批后面才到的内容不会单独运行；`watch` 重启后不会接着等没等完的那一批；`watch` 自己追平后退出（没有实时送达）时，会先把还在等的批次处理掉。`--exec` 不受影响：它还是每条各收到一次。
- **你自己的命令。** `dropit handlers add -- my-script --flag` 运行你自己的程序，内容走它的标准输入。
  用 `--agent claude`、`codex` 或 `agy` 选一个，权限由 dropit 限制（见下）。`grok`、`gemini`、`pi` 会从它自己的帮助里建议的参数开始，当作你自己的命令，要改参数用 `set auto argv='["…"]'`。
- **手动：** `dropit run auto notes.txt`，或 `pbpaste | dropit run auto -`。结果就落在那个文件旁边；你指定的文件从不被改动。
- **先看清再信它：** `dropit handlers test auto` 用示例内容显示确切的命令、工作目录、环境变量和完整输入。不加 `--run` 并确认，就什么都不运行。
- **暂停或跳过：** `dropit handlers pause`，或 `dropit watch --no-handlers`。失败只在 stderr 输出一行，接收照常。重新拉取到的文字不会被处理两次。
- **积压：** 一次到了很多条（离开一阵后拉取）时，只有最新的 **3** 条交给规则或 `--exec`，其余照常写入，并用一行说明漏了几条。用 `dropit handlers recent <n>`（0 = 全部）或 `dropit watch --recent <n>` 修改。
- **模型：** `dropit handlers set auto model=<名称>` 为 Claude Code、Codex CLI 或 Antigravity 指定模型；留空用它自己的默认。其他 agent 或你自己的命令，把模型参数写进命令参数（`set auto argv='["…","--model","…"]'`）。

**agent 被允许用什么**

dropit 按收到的内容分别决定：

| 收到的是 | Claude Code | Codex CLI | Antigravity（`agy`） |
|---|---|---|---|
| 文字 | 没有任何工具，只用文字回答 | 同左 | 同左 |
| 链接 | 打开链接指向的那一个网站；跳转到别的网站会被拒绝 | 由 OpenAI 打开那个网站，这次运行只拿到网址，没有别的内容 | 不打开网页，单独一条链接只保存 |
| 图片 | 空文件夹里那一个文件的副本，只读，别的都不行 | 随消息一起交给它，没有任何工具 | 随消息一起交给它，没有任何工具 |
| PDF | 同上 | 不支持 | 随消息一起交给它 |
| 音频、视频 | 不支持 | 不支持 | 随消息一起交给它 |

处理单独的文字或文件时 agent 无法联网，所以可以执行你文字里提的要求。

已在 Claude Code 2.1.354、Codex CLI 0.144.1、Antigravity 1.6.4 上验证：启动时都不带你自己的设置、指令、MCP 服务和 hooks；遇到它不认识的参数就不运行，不会放宽限制。它读不了的文件，结果里会写明。要用别的工具处理音频和视频，请用你自己的命令。Grok、Gemini、Pi 能被找到、也能选，但 dropit 没有验证过它们的权限能限制到什么程度，所以这些的限制要你自己来设。

如果你用早先的版本设置过 Codex，它的规则会自动改用上面的限制：当时建议的命令允许 Codex 打开这台电脑上的任何图片。

**请记住**

- **收到的内容是不可信输入。** 能从你账号里的设备投递的人，就能把文字送到 agent 面前，所以账号里只保留你自己的设备，或指定哪几台可以触发。也因此文字不给任何工具，内容也只会走 agent 的标准输入，从不放进命令行。
- **第一次启用时会告诉你：** 所有符合规则的内容，都会交给你选的 agent；dropit 不经手、不存。
- 规则存在 `~/.config/dropit/agents.json`，和存放密钥的文件分开。这个文件读不了的时候，dropit 从不删除或覆盖它，只会告诉你，然后不去动它。

### 不限制 agent

默认情况下，Claude Code 只拿到每条内容所需要的东西。如果你想要一个能做更多事的 agent（打开要登录的页面、用密钥读不公开的链接、调用技能或 MCP 服务、处理视频），把规则改成**不限制**：

```bash
dropit handlers set auto mode=open
```

这时 dropit 什么都不加、什么都不拿走：它启动的是 `claude -p --no-session-persistence`。Claude Code 按**你自己的设置**运行（技能、MCP 服务、hooks、指令、允许和拒绝规则），并带着**你的全部环境变量**，所以你导出的密钥它看得见。内容的文件照旧复制进工作文件夹。`dropit handlers set auto mode=auto` 可以改回去。

- **这是对安全影响最大的设置。** 收到的内容仍然不可信，持有你账号「只投递」密钥的人，可以把内容送到 agent 面前。不限制之后，这些内容能间接指挥一个拥有你自己全部权限的 agent，而且没有人在场确认。不再用的设备请移除，Claude Code 设置里的权限也请按这件事需要的程度收紧。
- **权限归你。** 运行是无人值守的，没有谁能被询问：需要批准的操作，除非你的 Claude Code 设置已经允许，否则会被拒绝。要让它做某件事，去那里允许。
- **要加限制：** 在 Claude Code 设置里写允许和拒绝规则，或者自己写命令，把能用的东西点名，例如
  `dropit handlers add -- claude -p --permission-mode dontAsk --allowedTools WebFetch --disallowedTools Bash`
  （见 `claude --help`：`--allowedTools`、`--disallowedTools`、`--permission-mode`、`--add-dir`）。你自己的命令只拿到 `PATH`、`HOME`、`USER`，它要用的密钥请放进你的脚本或钥匙串。
- **技能、工具、MCP 服务：** 在 Claude Code 里自己配置；不限制时它们会被加载，你的提示词里可以点名让它用（`dropit handlers edit auto`）。`dropit handlers test auto` 会显示命令，以及它会拿到的环境变量的名字（不显示值）。

**读视频里说了什么**（抖音、TikTok、B 站……）有一份分步的[指南](../docs/ai-videos.zh-CN.md)：要装的工具、一个小脚本、要放行什么，以及测过什么、没测什么。

有人会这样搭。下面都是你自己的搭法，不是 dropit 的功能，dropit 也没有验证过：

- *视频、音频：* 把你自己的脚本（比如下载器加语音转文字工具）当作命令：`dropit handlers add -- ./my-video.sh`。
- *要登录的页面：* 一个驱动浏览器、带自己保存的登录状态的 MCP 服务，在提示词里让它去用。
- *不公开的链接：* 密钥放在你的脚本或钥匙串里，由命令带上。

### 把每条内容交给你自己的命令

```bash
dropit watch ~/dropit --exec ./on-receive.sh --some-flag
```

`--exec` 后面的所有参数都是命令和它的参数，不经过 shell。来自你选择过的设备（`dropit handlers devices`，选择之前一台都没有）的每条新内容，在文件写好之后只交一次，以**一行 JSON 走标准输入**；不重试，也不拖住下一条：

```json
{"v":1,"seq":44,"device":"d_8f2k","kind":"url","source":"chrome-extension","created":"2026-10-04T07:30:00.000Z","batch":null,
 "text":"https://example.com/airmail","meta":{"title":"How Airmail Worked"},"note":null,"files":[]}
```

`device` 是投来它的设备，`files` 里是收到的文件的绝对路径。一起投来的几样各是一行，`batch` 是 `{"id":…,"index":…,"count":…}`：想把它们合起来，就收集 `id` 相同的行，收够 `count` 行。**每个字段都是不可信输入**：绝不要把它拼进 shell 命令行。

## 在正在使用的 AI 应用里

坐在电脑前和 Claude、Codex 或 Antigravity 对话时，让它读取你刚从手机发来的内容，也可以让它把结果发回手机。

```bash
dropit mcp install
```

它会列出这台电脑上的 AI 应用（Claude Code、Claude 桌面版、Codex 和 ChatGPT 桌面版、Antigravity、Cursor），确认一次，再用这些应用自己的命令加上 dropit。
这台电脑还没有加入账号时，浏览器会打开一个页面完成加入。已经打开的应用要重新启动，然后可以这样说：

- 「看一下我刚从手机发来的截图，这个报错是什么意思？」
- 「把做好的 PDF 发到我手机。」

装好后，它会询问是否开启[自动处理](#用-ai-agent-处理投来的内容)：新内容送达后由 AI 处理一次，不需要你开口。默认不开启；`--yes` 只表示同意配置应用，不会开启自动处理。

`dropit mcp install codex` 只配置一个应用；`--yes` 表示同意，不再询问；`dropit mcp remove` 撤销。其他支持 MCP 的应用，填写的命令是 `dropit mcp`。

它们能做什么，不能做什么：

- 查看收到的内容、读取、发送到你的设备，以及打开[自动处理](#用-ai-agent-处理投来的内容)的设置页面：由你在页面上决定，AI 不能代为更改。不能管理设备，不能付款，不能删除内容。
- 密钥和配对码不会出现在 AI 看到的内容里。配对码在你自己电脑提供的页面上输入，只有本机能打开。
- 读取不影响 `dropit watch` 接收；同一次会话里再看同一张图片，不再计一次下载。
- 图片直接给 AI 看；Linux 和 Windows 上限约 700 KB，更大的和其他文件一样保存。其他文件保存到 `~/Downloads/dropit`，不覆盖已有文件。
- 隐藏文件和文件夹、`~/Library`、系统目录、密钥文件都不会发送，通过链接指过去也一样。
- 收到的内容会标明来自另一台设备，不是你说的话。这能降低 AI 听从其中指令的风险，但不能完全避免：这些应用里的 AI 还有自己的工具，请保留应用自己的确认步骤。
  [用 AI agent 或你自己的命令处理收到的内容](#用-ai-agent-或你自己的命令处理收到的内容)的方式不同，那里的 AI 没有任何工具，或者只有处理这一条所需的权限。

同样的工具也有[插件](../plugin/README.zh-CN.md)，可以在这些应用里直接安装。两种方式选一种。

## 在 Mac 上随手就投

终端是引擎，下面这几样把它放到一个按键的距离。

| | 得到什么 | 怎么设置 |
|---|---|---|
| **Raycast** | 「Send to dropit」投剪贴板里的文字；「Send File to dropit」按路径投一个文件。结果（`✓ 已投递 #46  → 全部 · 14:19`）直接显示在 Raycast 里 | Raycast → *Extensions → Script Commands → Add Directory* → 选 `cli/raycast/` |
| **在任何 App 里右键选中的文字** | 「服务 → Send to dropit」 | 见下文 |
| **Alfred** | 一个投剪贴板的快捷键 | 见下文 |

**服务菜单**（用「自动操作」）：

1. 打开「自动操作」→ *新建文稿* → **快速操作**。*工作流程收到当前* **文本**，位于 **任何应用程序**。
2. 加一个 **运行 Shell 脚本**，*传递输入*选 **作为自变量**，粘贴下面两行（路径以 `command -v dropit` 的结果为准）：

   ```bash
   export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
   "$HOME/.local/bin/dropit" send "$1"
   ```

3. 存为「Send to dropit」。在任何地方选中文字 → 右键 → *服务* → *Send to dropit*。
   在 *系统设置 → 键盘 → 键盘快捷键 → 服务* 里还能给它配一个快捷键。

这样投出去没有任何提示。想看到结果 —— ✓ 或者失败原因 —— 把第二行换成：

   ```bash
   "$HOME/.local/bin/dropit" send "$1" 2>&1 | xargs -0 osascript -e 'on run a' -e 'display notification (item 1 of a) with title "dropit"' -e 'end run'
   ```

**Alfred：** 建一个 Workflow，**Hotkey** 触发器连到 **Run Script**（`/bin/bash`）：
`export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"; pbpaste | "$HOME/.local/bin/dropit" send`。

在 Linux 上，把 `pbpaste` 换成 `wl-paste` 或 `xclip -o -selection clipboard` 来读剪贴板。

## 一分钟装好

```bash
curl -fsSL https://raw.githubusercontent.com/smart-kits/dropit-client/main/cli/install.sh | sh    # 装进 ~/.local/bin，不用 sudo；需要 Node.js 18+
```

连 GitHub 较慢或连不上时，网站上有同一份脚本：`curl -fsSL https://dropit.smart-kits.xyz/install.sh | sh`。
两种方式都从 GitHub Release 下载程序，并要求和网站公布的校验值一致，否则不安装。连不上 GitHub 时安装网站上的文件，并在最后说明没有和 GitHub 核对。

再运行一次就是更新。习惯用 git？`git clone https://github.com/smart-kits/dropit-client.git`，
把 `cli/dropit` 链接到 `PATH` 里的某个目录。

然后加入你的账号：

```bash
dropit pair K7M2QX     # 用一台已经在用的设备上的配对码（网页收件箱的「设备」页；Obsidian 的「设置 → dropit」）
dropit pair            # 只在你的第一台设备上用：创建账号
dropit me              # free · 2/2 台设备 · 1.2/100 MB · 单个文件最大 10 MB · 实时送达可用
```

> 已经加入过的机器上直接运行 `dropit pair`，会停下来说明，不会把你切到一个空的新账号。
> 要加入另一个账号，带上它的配对码；确实要在这里另建一个账号，用 `dropit pair --new`。
> 创建或加入时会先打印一行说明（加入会发送什么，以及隐私说明链接）。主机名太长时，设备名里会被截短；用替换了别的设备的配对码加入时，会说明替换了哪一台。
> 如果这个网络今天已经建了很多账号，创建时可能要多等几秒（显示「正在准备账号…」），不会再把你打发去浏览器。

## 在这里管理账号

| 命令 | 作用 |
|---|---|
| `dropit code` | 给新设备生成 6 位配对码，5 分钟内有效 —— 在那台设备上输入，或在另一个终端里 `dropit pair <配对码>`。设备名额满时，会自动选闲置最久的一台让新设备替换，并告诉你是哪台；`--replace <名字或编号>` 可换一台（重名要用编号；这台机器不能被替换）。没有别的设备可替换时不出码，提示先 `dropit revoke <编号>` 移除一台。在终端里会继续等待，并显示加入的是哪台设备，以及不是你的设备时用来移除它的命令；Ctrl+C 只停止等待，配对码仍然有效。在脚本里输出配对码后直接结束 |
| `dropit me` | 套餐、用了几台设备、用了多少空间、单个文件最大多少、实时送达开没开；下面一行是已用多少天、已投多少条；付费一年快到期或刚到期时再多一行 |
| `dropit devices` | 账号里的每一台设备：最近什么时候在线、哪台是这台、哪台只能投递、投递默认发给哪几台（`→ 默认`），以及它的 ID —— 服务给了短码时，最上面还有一行 `账号：xxxxxxxx`（用来认这是哪个账号）；末尾一行 `已用 / 上限`，满了会加一句「名额已满」；其他可接收的设备有两台以上时，再加一行 `默认投给：…  （改：dropit target …）` |
| `dropit target` | 这台电脑上，投递默认发给哪些设备；`dropit target <设备名…\|all>` 设置它（见「投递」） |
| `dropit upgrade` | 打印这个账号的套餐页链接。提示里的链接只在一小段时间内有效，过期了运行它取新的；付费版不自动续费的账号，会得到升级为终身版的链接 |
| `dropit rename [设备] <名称>` | 修改设备在各端列表里显示的名称。`dropit rename "公司 Mac"` 修改这台机器；`dropit rename 手机 "厨房平板"` 修改另一台，设备写名称或编号 |
| `dropit revoke <device_id>` | 立刻移除另一台设备并释放名额 —— 丢了的笔记本、换下来的旧手机。在终端里会先问一句（`确定移除「名称」？(y/N)`），`--yes` / `-y` 跳过；没有终端（脚本里）不带 `--yes` 会拒绝。`--not-mine` 用于不认识的设备：不再确认，并同时作废还有效的配对码。填本机自己的编号就是退出这台机器，等同于 `dropit logout`。没写编号或编号不存在，会直接说明并指向 `dropit devices` |
| `dropit logout` | 退出这台机器：先确认（`--yes` 跳过），然后把这台机器从账号里移除，并清掉本机的令牌和设备编号；正在运行的 `dropit watch` 几秒内停止。已收到的文件和处理规则都保留；要重新加入，`dropit pair` |
| `dropit version` | 当前安装的版本 —— 每个版本在 GitHub 上都有对应的 Release（`cli-<版本号>`） |

配对码很宽容：大小写、空格、短横线，`0`/`O` 或 `1`/`I`/`l` 搞混都没关系。

## 出问题时

| 它说 | 意思是 | 怎么办 |
|---|---|---|
| `还没配对` | 这台机器还没加入 | `dropit pair <配对码>` |
| `这台设备已不在账号中` · `设备已被移除` | 这台机器被从账号里移除了 | 拿一个新配对码，`dropit pair <配对码>` |
| `配对码无效或已被使用……` · `配对码已过期` | 输错了、用过了，或者超过了 5 分钟 | 先在显示配对码的设备上看设备列表：有不认识的设备就移除它，再重新生成一个 |
| `设备数已达上限` | 套餐的设备名额用完了 | `dropit devices`，再 `dropit revoke <id>` 一台不用的 |
| `超过了单条上限 10 MB，付费版单个文件最大 100 MB` | 文件超过了套餐的单个文件上限 | 投小一点的文件，或者投它的链接 |
| `网络不可用（试过 N 个地址）` | 没网，或者代理拦住了 | 检查网络或代理 |
| `Node.js < 22，没有全局 WebSocket` | 实时送达需要 Node.js 22+ | 升级 Node.js，或者定时运行 `watch` |

## 其他

- 设置存在 `~/.config/dropit/config.json`（只有你能读）：这台机器的钥匙、在队列里的进度、`watch` 的文件夹。
  千万别分享或提交它。
- 没能连上服务的投递会在这个文件里记下次数、原因和类别（文字或文件），随下一次请求告知，不带编号和内容。
- 终端加入后是一台完整权限的设备：能投、能收、能添加设备。
- `DROPIT_TRACE=1 dropit …` 会在 stderr 给每个请求打印一行：方法、路径、状态、耗时。不含密钥和内容，可以贴进问题反馈里。
- 输出默认英文，`LANG` 是中文时显示简体中文；用 `DROPIT_LANG=en` 或 `DROPIT_LANG=zh` 强制指定。
- 问题和建议：[反馈页](https://dropit.smart-kits.xyz/feedback?client=cli)，或[提一个 issue](https://github.com/smart-kits/dropit-client/issues)（是公开的 —— 别贴 token，`dk_…`）。


## 其他设备

你的每台设备都有对应的 dropit 客户端，用配对码加入同一个账号。哪些能发、哪些能收、怎么搭配：
[所有客户端](../README.zh-CN.md#你的每台设备上)。或者在任何设备上打开 [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz)，它会推荐一个。

## 许可证

[MIT](../LICENSE)
