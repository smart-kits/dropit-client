# dropit：在 AI 应用里使用

[English](./README.md) · **简体中文**

在电脑上的 AI 应用里直接使用手机发来的内容：手机发一张截图，对 AI 说「看一下我刚发的」；处理完，让它把结果发回手机。它是 [dropit](https://github.com/smart-kits/dropit-client) 的一部分，dropit 在你自己的设备之间传递内容。

## 可以这样说

- 「看一下我刚从手机发来的截图，这个报错是什么意思？」
- 「把我发来的三张照片作为插图放进报告。」
- 「把做好的 PDF 发到我手机。」
- 「我今天从手机发过哪些内容？」

## 安装

这台电脑要有 [Node.js](https://nodejs.org) 18 或更新版本。

| 应用 | 在终端运行 |
|---|---|
| Claude Code（Claude 桌面版在本机执行任务时也使用它） | `claude plugin marketplace add smart-kits/dropit-plugin`，再运行 `claude plugin install dropit@dropit` |
| Codex 和 ChatGPT 桌面版 | `codex plugin marketplace add smart-kits/dropit-plugin`，再运行 `codex plugin add dropit@dropit` |
| Antigravity | `agy plugin install https://github.com/smart-kits/dropit-plugin` |

一次配置多个应用：安装 [dropit 命令行](https://github.com/smart-kits/dropit-client/tree/main/cli) 后运行 `dropit mcp install`，它会找出这台电脑上的 AI 应用，确认一次后全部配好。两种方式选一种，不要同时使用。

**第一次使用时**，浏览器会打开一个页面。输入已有 dropit 的设备上显示的配对码（「设备」→「添加设备」）；也可以在页面上创建账号，再用二维码添加手机。这个页面由你自己的电脑提供，只有本机能打开。配对码不经过 AI。

## 三个工具

| 工具 | 作用 |
|---|---|
| `list_recent` | 列出其他设备最近发来的内容 |
| `read_items` | 读取内容：文字、图片、较小的文本文件。其他文件保存到 `Downloads/dropit`，不覆盖已有文件 |
| `send_to_devices` | 把文字、链接或文件发到你的设备，也可以指定其中一台 |

## 它运行、发送和保存什么

- 只运行一个文件 [`server.cjs`](./server.cjs)，由 AI 应用启动，随它结束。不需要其他安装包，不在后台运行，不做使用统计。
- 只连接 dropit 服务（`dropit.smart-kits.xyz`）：在工具被使用时，以及连接这台电脑时。连接时会发送电脑名称和一个设备指纹摘要，只用来管理设备。
- 账号密钥保存在 `~/.config/dropit/config.json`，只有你能读取，不会出现在 AI 看到的内容里。dropit 命令行使用同一个文件，所以这台电脑只占一个设备名额。
- 工具返回的内容会交给你正在使用的 AI 应用，按那个应用自己的条款处理。
- 图片超过约 700 KB 时一次返回不下：在 macOS 上用系统自带的 `sips` 缩小；在 Windows 和 Linux 上保存到 `Downloads/dropit`，把路径交给 AI。

**外来内容**：收到的内容会标明来自另一台设备，不是你说的话。AI 应用仍可能被读到的文字误导，重要操作请保留应用自己的确认步骤。隐藏文件和文件夹、`Library`、系统目录和密钥文件不会被发送。

要让这台电脑退出账号，在 [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz) 的「设备」页移除它。

[隐私说明](https://dropit.smart-kits.xyz/privacy) · [问题与反馈](https://github.com/smart-kits/dropit-client/issues) · MIT
