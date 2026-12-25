# Dropit（Raycast 扩展）

把眼前的内容发到其他设备，也在这台 Mac 上取走其他设备发来的内容。不用自建服务器，也不用注册账号：设备之间用 6 位配对码加入，不需要在同一个网络里。

| 命令 | 作用 |
|---|---|
| **Send Clipboard** | 发送剪贴板里的文字、链接、图片或已复制的文件，不打开窗口 |
| **Send Selection** | 发送访达里选中的文件，或其他应用里选中的文字，不打开窗口 |
| **Compose Item** | 写一段文字、附上最多 10 个文件，发给全部设备或指定的设备 |
| **Show Received Items** | 其他设备最近一周发来的内容：拷贝、粘贴、打开链接、把文件保存到「下载」 |

在 Raycast 设置里给 *Send Clipboard* 和 *Send Selection* 设快捷键，在任何应用里按一下就能发送。

## 设置

1. 运行 **Show Received Items**。
2. 在已经使用 dropit 的设备上选择「加一台设备」，会显示配对码。
3. 输入配对码。

还没用过 dropit？先打开 [dropit.smart-kits.xyz](https://dropit.smart-kits.xyz)，再从那里加入这台 Mac。

如果这台 Mac 上的 `dropit` 命令行工具已经加入，就不用设置：扩展使用同一把钥匙，这台 Mac 在账号里仍是一台设备。

## 说明

- **不在后台运行。** 只在打开列表或按 ⌘R 时获取新内容。
- **Send Selection** 读取选中的文字需要「辅助功能」权限，第一次使用时 macOS 会询问。
- 一次复制多个文件时，系统只把其中一个交给扩展。请在访达里选中它们，改用 *Send Selection*。
- 不能发送文件夹，请先压缩。
- 收到的内容在 Raycast 的加密存储里保留一周，退出账号时清空。扩展里没有任何统计。[隐私说明](https://dropit.smart-kits.xyz/privacy)
- 界面只有英文，这是 Raycast 商店的要求。
