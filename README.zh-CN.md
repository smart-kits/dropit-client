# dropit

[English](./README.md) · **简体中文**

**一次投递，所有设备都收到。**

![手机、浏览器、Obsidian、思源、终端和 AI 应用使用同一个账号：照片和视频到达所有设备；一句话带着来源网页，只发给一台设备；文件进入文件夹；命令跑完后通知手机；文件附上要求，由你自己的 AI 处理；关着的设备打开后自动补齐。](./media/overview-tour.webp)

<sub>手机界面是画的，其余画面以及所有发出和收到的内容都是真实的。画面内容：Wikivoyage 的 Alfama 页面（CC BY-SA），地图数据 © OpenStreetMap 贡献者 · Pitamakan 湖的照片（美国冰川国家公园，公共领域）· 空间站拍摄的星轨（NASA/Anil Menon）。其余页面和文件是为演示自制的。</sub>

手机上的一个链接、浏览器里的一段文字、终端里的一个文件：一步投递，几秒后它就在笔记软件、电脑的文件夹、手机或任何浏览器里。
需要时，还可以**由你自己的 AI 接着处理**。

- **不离开当前应用。** 系统分享、右键菜单、快捷键，或终端里的一行命令，不用切换应用。
- **设备之间不需要任何连接。** 不用数据线，不用同一个 Wi-Fi；接收的设备可以不在线，联网后自动补齐。
- **没有必选项。** 默认送达所有设备；需要时可以只选几台，或附加一句说明。
- **由你自己的 AI 处理。** 投递 PDF 时附上「列出里面的日期」，电脑上的 Claude Code、Codex 或 Antigravity 就会处理。
- **是否送达看得见。** 每次投递都显示成功，或写明失败原因。
- **不要姓名、邮箱或手机号。** 免费使用，客户端开源，内容到期自动删除：保留 7 天，付费版 10 天。

大部分客户端都在这个仓库里，另有两个在单独的仓库：
[dropit-obsidian](https://github.com/smart-kits/dropit-obsidian) 和 [dropit-siyuan](https://github.com/smart-kits/dropit-siyuan)。

## 你的每台设备上

| 在 | 用 | 最顺手的用法 | 说明 |
|---|---|---|---|
| **iPhone · iPad** | **dropit** 快捷指令 | 在任何 App 里「分享」→ **dropit** —— 照片、视频、文件、链接、文字。绑定到「轻点背面」后，敲两下手机背面就投剪贴板 | [shortcuts/](./shortcuts/README.zh-CN.md) |
| **Android** | dropit App（官网或 Releases 里的 APK） | *分享* → **dropit**，不离开当前应用，还可以附加说明；有内容到达时弹出通知 | [mobile/](./mobile/README.zh-CN.md) |
| **Chrome · Edge** | 扩展（[Chrome 应用商店](https://chromewebstore.google.com/detail/lfmnddendhgpgleplebbkkhipjiohpba) · [Edge 加载项](https://microsoftedge.microsoft.com/addons/detail/immpgljphljljmffjmigdeolmkokcnhj)） | 点图标按<kbd>回车</kbd>，投这个页面连同标题；<kbd>Alt</kbd>+<kbd>Shift</kbd>+<kbd>S</kbd> 投选中的文字；右键图片投文件本身；截图直接粘贴 | [extension/](./extension/README.zh-CN.md) |
| **Obsidian**（桌面、移动） | 插件 | 投来的一切都成为笔记 —— 有标题、图片嵌在里面、出处带链接；右键把笔记和文件发出去 | [dropit-obsidian](https://github.com/smart-kits/dropit-obsidian/blob/main/README.zh-CN.md) |
| **思源笔记**（桌面、手机、Docker） | 插件 | 投来的内容自动成为文档；内容块、文档和图片从菜单发出 | [dropit-siyuan](https://github.com/smart-kits/dropit-siyuan/blob/main/README.zh-CN.md) |
| **终端**（macOS、Linux） | `dropit` | `pbpaste \| dropit send`、`dropit send -f report.pdf`；`dropit watch` 把收到的内容保存到文件夹；还能接 Raycast、Alfred、服务菜单 | [cli/](./cli/README.zh-CN.md) |
| **Raycast**（macOS） | 扩展（尚未上架 Raycast 商店） | 一个快捷键发剪贴板、选中的内容或几个文件；查看其他设备发来的内容 | [raycast/](./raycast/README.zh-CN.md) |
| **Claude · Codex · Antigravity** | Claude 桌面版：双击一个文件安装。其他应用：把一句话发送给 AI，或安装插件 | 「看一下我刚从手机发来的截图」「把做好的 PDF 发到我手机」 | [plugin/](./plugin/README.zh-CN.md) |
| **任何浏览器** | 网页收件箱 [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz) | 不用安装：打字、粘贴、把文件拖进来；查看和下载收到的东西；添加和移除设备 | [见下文](#网页收件箱) |

在任何设备上打开 [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz)，它会推荐适合这台设备的客户端，
每个客户端的安装步骤都在「设备」页里。

### 谁能发、谁能收

一个账号，账号里的每台设备都互通。有的客户端只能发，挑之前先看清：

| | 能发 | 能收 | 收到的东西出现在哪 |
|---|---|---|---|
| **iPhone 快捷指令** | ✓ | — | 在 Obsidian 手机版，或 Safari 里的网页收件箱里看 |
| **Android App** | ✓ | ✓ | 弹一条通知（复制 · 打开 · 分享），App 里也有 |
| **Chrome · Edge 扩展** | ✓ | ✓（打开弹窗或点「刷新」时取；没有通知） | 弹窗里一份列表：复制 · 打开 · 下载 |
| **Obsidian** | ✓（右键） | ✓ | 一篇笔记，有标题，图片嵌在里面 |
| **思源笔记** | ✓（内容块、文档、图片的菜单） | ✓ | 一篇文档，自动命名，图片在正文中 |
| **终端** | ✓ | ✓ | 一个文件夹（`dropit watch`） |
| **Raycast** | ✓ | ✓（打开列表或按 <kbd>⌘</kbd><kbd>R</kbd> 时取） | Raycast 里的一份列表 |
| **AI 应用**（插件、`dropit mcp`） | ✓（你提出要求时） | ✓（你提出要求时） | 对话里；文件在 `Downloads/dropit` |
| **网页收件箱** | ✓ | ✓（页面打开时自动取） | 网页上 |
| **书签小工具** | ✓ | — | — |

### 怎么搭配

- **iPhone + 一台写东西的电脑。** iPhone：快捷指令（在任何 App 里发）。电脑：Obsidian，所有东西都落成笔记
  （想在 iPhone 上看电脑发来的，用装了同一个插件的 Obsidian 手机版，或 Safari 里的网页收件箱）。
- **Android + 一台电脑。** Android：装 App，能发能收。电脑：用浏览器扩展发你正在看的页面，用 Obsidian、终端或网页收件箱接收。
- **什么都不想装。** 每台设备上都用网页收件箱：打字、粘贴、拖文件进来；页面打开时新内容自动出现。
- **脚本和构建。** 终端：`dropit send "构建完成 ✅"`，手机会通知你。

每台设备用配对码加进来（见下面的「三步开始」）：在第一台上建号、显示配对码，其他设备输入它。

## 用上它的一天

- **地铁上**，手机里看到一篇文章：「分享」→ **dropit**。到了工位，它已经是 Obsidian 里的一篇笔记，标题和简介都在。
- **工位上**，浏览器里一段话：选中，<kbd>Alt</kbd>+<kbd>Shift</kbd>+<kbd>S</kbd>。手机上收到这段话，还附着原网页的链接。
- **一张等会儿要在手机上用的截图**：<kbd>Alt</kbd>+<kbd>Shift</kbd>+<kbd>D</kbd>、<kbd>⌘</kbd><kbd>V</kbd>、<kbd>回车</kbd>。
- **借来的电脑**：打开网页收件箱，用配对码加入，把文件拖进去，退出 —— 这台设备立刻从你的账号里消失。
- **不在电脑旁**：从手机投一份 PDF，写上「把里面的日期列出来」；家里电脑上你自己的 AI agent 读完，结果保存在那台电脑上，也可以设置为发回手机（[一条命令设置](./cli/README.zh-CN.md#用-ai-agent-处理投来的内容)）。
- **一个要跑很久的构建**：`make && dropit send "构建完成 ✅"`，手机会告诉你。

## 网页收件箱

![在任何浏览器里打开网页就能开始；iPhone 扫码后，分享面板里就有了 dropit；照片和视频、再到两个文件，分别到达浏览器和电脑的文件夹；轻点手机背面两下，拷贝的文字就到了；最后把登机牌只发回这台 iPhone。](./media/web-ios-tour.webp)

<sub>iPhone 的界面是画的，发出和收到的内容是真实的。画面内容：Pitamakan 湖的照片（美国冰川国家公园，公共领域）· 空间站拍摄的星轨（NASA/Anil Menon）。其余页面和文件是为演示自制的。</sub>

[dropit.smart-kits.xyz](https://dropit.smart-kits.xyz)，任何浏览器、手机电脑都行，什么都不用装。

**投**

- 在信封里打字或粘贴，按<kbd>回车</kbd>（或点红色的「投递」按钮）。<kbd>Shift</kbd>+<kbd>回车</kbd> 换行。
- **把文件拖到页面任意位置**、粘贴截图，或者点「选文件」—— 一次最多 10 个，和文字一起作为一整份投出。
- 没有投成的会留在原处，写明原因并可以重试；已经写好的内容不会丢失。

**收**

- 分「收到的」和「投出的」两份列表。每一行写明时间和来自哪台设备，链接显示标题。「复制」「打开」「下载」点一下即可，
  「投出的」里能看到哪些设备已经收到。
- 页面打开时，新内容会自己出现；点「拉取新内容」可以马上取。「重新拉取…」可以拉回全部、最近 N 条或最近 N 天。

**设备**

- 「生成配对码」给出 6 位配对码和二维码（已经帮你复制好）。用手机相机扫，或者在另一台设备上输入；新设备加入后页面会自己发现。
- 账号里的每台设备、最近一次在线时间。点铅笔图标可以改名，点「移除」立刻移除。
- 页面最下面的「删除账号」会删掉账号和里面还保留的全部内容。
- 你的套餐和用了多少空间，以及免费版和付费版的对照。
- 「生成 bookmarklet」给你一个书签：在任何浏览器里点它，就投当前页面或选中的文字，什么都不用装。
  每个 bookmarklet 都是单独的一台只能投递的设备。

**要知道的：** 在浏览器里加入，它就成了你的一台设备 —— 在借来的电脑上，点「在这台浏览器上退出」，
立刻从你的账号里移除。界面有中英文（右上角切换），跟随你的浅色或深色设置。

## 三步开始

1. **第一台设备创建账号。** 网页收件箱：「临时用？在浏览器里直接用」→「创建新账号」。
   或者终端里 `dropit pair`；Obsidian 里「设置 → dropit → 创建新账号」；浏览器扩展里点加入表单下面的「创建新账号」。
2. **在这台设备上调出配对码：** 网页收件箱 →「设备」→「生成配对码」；终端 `dropit code`；
   Obsidian「设置 → dropit → 添加设备」；浏览器扩展：建号后直接显示，之后点弹窗顶部的「+ 加一台设备」。
3. **在其他每台设备上用配对码加入** —— 或者用手机相机扫它的二维码。
   在 iPhone 上扫码，会打开快捷指令的设置并填好配对码 —— 点「设置快捷指令」即可。

配对码 5 分钟有效、只能用一次，而且很宽容：大小写、空格、短横线，`0`/`O` 或 `1`/`I`/`l` 搞混都没关系。

**安装文件从哪来。** 每个客户端的每个版本都是一个 [GitHub Release](https://github.com/smart-kits/dropit-client/releases)
（`extension-…`、`cli-…`、`shortcut-…`；Obsidian 插件的[在它自己的仓库里](https://github.com/smart-kits/dropit-obsidian/releases)），
说明里列着每个文件的 SHA-256。[dropit.smart-kits.xyz](https://dropit.smart-kits.xyz) 上的下载是逐字节一样的副本，
给连不上 GitHub 的地方用；安装脚本装之前会先核对哈希。

用 AI 编程助手（Claude Code、Codex、Cursor……）？把这段贴给它：

```text
Install dropit on this machine for me by following
https://raw.githubusercontent.com/smart-kits/dropit-client/main/AGENTS.md
Ask me before creating an account, and never show or commit my token.
```

它会装好终端客户端并加入账号、确认能用，需要你动手的部分（加载浏览器扩展、添加 iPhone 快捷指令）会告诉你具体点哪里。
给 AI 的说明在 [AGENTS.md](./AGENTS.md)。

## 你可以放心的

- **什么都不用选。** 投递时从不问问题，投出去就到你所有的设备。
- **投没投到，一看就知道。** 每个客户端都会明确告诉你投到了，或者明确说为什么没投成 —— 断网绝不会显示成功。
- **不丢一条，也不重复。** 接收端只在内容安全写好之后才往前走：崩溃最多重复一条，绝不会漏一条。
  一分钟内紧挨着投两次同样的东西（手滑连点、重试），只存一份。
- **每台设备各管各的。** 每台单独加入、单独移除。只能投递的设备 —— iPhone 快捷指令、bookmarklet —— 读不到你投过的任何东西。
- **小而开放。** 终端客户端只是一个 Node.js 文件；浏览器扩展直接加载就能用；两者都没有构建步骤，也没有依赖。

## 安全与隐私

- 每台设备的钥匙只存在那台设备上 —— 终端：`~/.config/dropit/config.json`（只有你能读）；
  扩展：浏览器的扩展本地存储；Obsidian：应用在这台设备上的本地存储，不在 vault 内；网页收件箱：浏览器的本地存储。
- 钥匙分两种：**完整权限**（能投、能收、能添加设备）和**只能投递**。iPhone 快捷指令和 bookmarklet 是只能投递的，
  就算泄露也读不到你的内容。浏览器扩展不管是创建账号还是用配对码加入，拿的都是完整权限的钥匙：能把你的其他设备加进来、列出它们投来的内容，
  泄露了也能读到你的内容，所以在不是你自己的电脑上用完记得退出。钥匙只存在扩展自己的本地存储里，不随浏览器同步。
  用早先版本加入的扩展钥匙是只能投递的，直到你在里面选「在这台浏览器上接收」并输入一个已有完整权限的设备给的码。
- 设备丢了？在任何另一台设备上移除它：网页收件箱 →「设备」→「移除」，或者 `dropit devices` 再 `dropit revoke <id>`。
- 在扩展里退出，会把它从账号里移除。同一台电脑上重新加入或重新配对（比如重装之后）会替换之前那次，不再多占名额。
  为了认出来，客户端会带上它原来的钥匙（如果还有），以及一个设备指纹：几项不常变的信息的 SHA-256 摘要
  （扩展：浏览器品牌、平台、CPU 核数、内存、时区、显卡；终端：主机名、用户、系统、CPU、内存、机器 ID 和配置文件路径）。
  离开设备的只有摘要，它也不是登录凭证。
- 服务上存了什么、存多久、谁能看到：[隐私说明](https://dropit.smart-kits.xyz/privacy)。

## 问题和建议

[提一个 issue](https://github.com/smart-kits/dropit-client/issues)。每个客户端里都有入口：扩展在弹窗底部，
网页收件箱在页面底部，终端在 `dropit` 的帮助文字里，Obsidian 在「设置 → dropit → 反馈」。
issue 是公开的 —— 千万别贴钥匙（`dk_…`）。账号相关、不方便公开的问题，发邮件到 [support@dropit.smart-kits.xyz](mailto:support@dropit.smart-kits.xyz)。

## 参与开发

- 第一次提交前打开密钥扫描，这样钥匙永远进不了仓库：

  ```bash
  brew install gitleaks          # 或见 https://github.com/gitleaks/gitleaks
  git config core.hooksPath .githooks
  ```

- 推送前跑测试（没有依赖）：`node test/i18n.test.mjs`、`node test/extension.test.mjs`、`node test/cli-render.test.mjs`、`node test/cli-logic.test.mjs`、`node test/mcp.test.mjs`；改了 `raycast/`，先在里面 `npm ci`，再跑 `node test/raycast.test.mjs`。
- 每条界面文案都在英文和中文两张表里；两边都要加，不然测试会失败。
- 提交信息用英文。文档成对：`README.md`（英文）和 `README.zh-CN.md`（简体中文）—— 两份都要改。

界面跟随你的语言：默认英文，系统、浏览器或 Obsidian 设为中文时显示简体中文。
终端读 `LANG`；用 `DROPIT_LANG=zh` 或 `DROPIT_LANG=en` 强制指定。

## 许可证

[MIT](./LICENSE)
