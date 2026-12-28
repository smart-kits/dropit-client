# dropit：在 AI 应用里使用

[English](./README.md) · **简体中文**

**手机上的内容，直接进入和 AI 的对话；AI 做好的结果，直接发到手机。**

从手机投递一张截图，对 AI 说「看一下我刚发的」，不用数据线，也不用邮箱中转或到处找文件。处理完成后，让它把结果发到手机。支持 Claude Code、Claude 桌面版、Codex、ChatGPT 桌面版和 Antigravity。

它是 [dropit](https://github.com/smart-kits/dropit-client) 的一部分：一次投递，所有设备都收到。免费使用，不需要邮箱或手机号。

![手机、浏览器、Obsidian、思源、终端和 AI 应用使用同一个账号：照片和视频到达所有设备；一句话带着来源网页，只发给一台设备；文件进入文件夹；命令跑完后通知手机；文件附上要求，由你自己的 AI 处理；关着的设备打开后自动补齐。](https://raw.githubusercontent.com/smart-kits/dropit-client/main/media/overview-tour.webp)

<sub>手机界面是画的，其余画面以及所有发出和收到的内容都是真实的。画面内容：Wikivoyage 的 Alfama 页面（CC BY-SA），地图数据 © OpenStreetMap 贡献者 · Pitamakan 湖的照片（美国冰川国家公园，公共领域）· 空间站拍摄的星轨（NASA/Anil Menon）。其余页面和文件是为演示自制的。</sub>

## 可以这样说

- 「看一下我刚从手机发来的截图，这个报错是什么意思？」
- 「把我发来的三张照片作为插图放进报告。」
- 「把做好的 PDF 发到我手机。」
- 「我今天从手机发过哪些内容？」

## 安装

**Claude 桌面版**（Mac、Windows），在应用自己的对话中使用：下载 [dropit.mcpb](https://dropit.smart-kits.xyz/downloads/dropit.mcpb)，双击打开，点 Install。不需要安装其他程序。双击没有反应时，在 Settings → Extensions → Advanced settings → Install Extension 中选择这个文件。组织禁止安装扩展的，需要管理员允许。更新时用同样的方法安装新版本，直接覆盖。

**其他应用**需要 [Node.js](https://nodejs.org) 18 或更新版本。最简单的方式是让 AI 安装，把这句话发送给它：

> 请按照 https://dropit.smart-kits.xyz/ai-setup.txt 的说明，在你所在的应用中安装 dropit。

也可以自己安装：

| 应用 | 在终端运行 |
|---|---|
| Claude Code（包括在 Claude 桌面版中运行的） | `claude plugin marketplace add smart-kits/dropit-plugin`，再运行 `claude plugin install dropit@dropit` |
| Codex 和 ChatGPT 桌面版 | `codex plugin marketplace add smart-kits/dropit-plugin`，再运行 `codex plugin add dropit@dropit` |
| Antigravity | `agy plugin install https://github.com/smart-kits/dropit-plugin` |

一次配置多个应用：安装 [dropit 命令行](https://github.com/smart-kits/dropit-client/tree/main/cli) 后运行 `dropit mcp install`，它会找出这台电脑上的 AI 应用，确认一次后全部配好。两种方式选一种，不要同时使用。

**第一次使用时**，浏览器会打开一个页面。输入已有 dropit 的设备上显示的配对码（「设备」→「加一台设备」）；也可以在页面上创建账号，再用二维码添加手机。这个页面由你自己的电脑提供，只有本机能打开。配对码不经过 AI。

## 工具

| 工具 | 作用 |
|---|---|
| `list_recent` | 列出其他设备最近发来的内容 |
| `read_items` | 读取内容：文字、图片、较小的文本文件；已经自动处理过的，一并给出结果；正在处理的会说明。其他文件保存到 `Downloads/dropit`，不覆盖已有文件 |
| `send_to_devices` | 把文字、链接或文件发到你的设备，也可以指定其中一台 |
| `list_devices` | 列出账号下的设备，并指出哪一台是这台电脑 |
| `add_device` | 打开一个页面，显示配对码和二维码，用来添加另一台手机、电脑或浏览器。配对码只在这个页面上，不会出现在对话中 |
| `set_up_automatic_processing` | 打开自动处理的设置页面，页面上也可以断开这台电脑。只能打开页面，由你在页面上决定 |
| `show_progress` | 在能显示面板的应用里，列出正在处理和已完成的内容，并可查看结果 |

## 自动处理新内容

默认关闭。连接电脑后，同一个页面会询问是否开启；之后要开启、更改或关闭，对 AI 说「设置 dropit 的自动处理」。

- 你指定的设备投递内容后，由这台电脑上的 Claude Code、Codex 或 Antigravity 在后台处理，不需要在对话中提出要求。使用你自己的 AI 账号，每小时最多 10 次，每天最多 30 次。
- 处理要求由你填写，默认是文字和链接总结要点，图片提取文字。投递时附加了说明的，按说明处理。
- 收到的内容和结果保存在 `~/dropit`；也可以选择把结果作为一条新内容发回投递的设备，每条占用 1 次当日投递次数。
- **处理进展看得见**，各个应用的方式相同：在任何应用中问「刚才投递的内容处理好了吗」，或在设置页查看最近 10 条。能显示面板的应用（例如 Claude 桌面版）还会打开一个自动更新的面板，列出正在处理和已完成的内容，并可查看结果。面板在你用 dropit 读取内容时打开，不占用 AI 额度，可以在设置页关闭。
- 需要 Mac 或 Linux，以及 Node.js 22 或更新版本。暂不支持 Windows。

## 它运行、发送和保存什么

- 平时只运行一个文件 [`server.cjs`](./server.cjs)，由 AI 应用启动，随它结束。不需要其他安装包，不做使用统计。
- 只有在你开启自动处理后才会在后台运行：[`dropit.cjs`](./dropit.cjs)（即 dropit 命令行）复制到 `~/.local/share/dropit`，登录电脑时自动启动。关闭后不再启动。
- 处理进展只记录在本机的 `~/.config/dropit/agent`。
- 只连接 dropit 服务（`dropit.smart-kits.xyz`）：在工具被使用时，以及连接这台电脑时。连接时会发送电脑名称和一个设备指纹摘要，只用来管理设备。
- 账号密钥保存在 `~/.config/dropit/config.json`，只有你能读取，不会出现在 AI 看到的内容里。dropit 命令行使用同一个文件，所以这台电脑只占一个设备名额。
- 工具返回的内容会交给你正在使用的 AI 应用，按那个应用自己的条款处理。
- 图片超过约 700 KB 时一次返回不下：在 macOS 上用系统自带的 `sips` 缩小；在 Windows 和 Linux 上保存到 `Downloads/dropit`，把路径交给 AI。

**外来内容**：收到的内容会标明来自另一台设备，不是你说的话。AI 应用仍可能被读到的文字误导，重要操作请保留应用自己的确认步骤。隐藏文件和文件夹、`Library`、系统目录和密钥文件不会被发送。

## 断开和卸载

对 AI 说「断开这台电脑和 dropit 的连接」，在打开的页面上确认。自动处理随即停止，这台电脑从账号中移除，电脑上的所有 AI 应用和 `dropit` 命令行都会断开；已收到的内容和结果仍保留在文件夹中。之后再到应用中卸载扩展或插件。

只卸载扩展不会停止自动处理。如果已经卸载，在终端运行 `node ~/.local/share/dropit/dropit.cjs watch --off`，再到 [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz) 的「设备」页移除这台电脑。

[隐私说明](https://dropit.smart-kits.xyz/privacy) · [问题与反馈](https://github.com/smart-kits/dropit-client/issues) · MIT
