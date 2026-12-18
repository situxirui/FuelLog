# 参与 FuelLog 开发

欢迎一起改进油耗小记。没有开发环境也可以参与，例如报告机型兼容问题、核对油耗结果或改进使用说明。

## 反馈问题

在 [Issues](https://github.com/situxirui/FuelLog/issues) 搜索相近问题。新反馈请尽量写明应用版本、Android 版本、操作步骤、预期结果和实际结果。涉及油耗计算时，可以用三条虚构记录说明里程、升数、金额、加满和漏记标志。请勿提交真实车辆账本、车牌、位置、网盘地址、密钥或口令。

## 提交修改

1. Fork 仓库，从 `main` 创建分支。较大的改动可以先在 Issues 讨论。
2. 每次集中改进一个功能。关注离线可用性、旧备份兼容性和手机资源占用。
3. 在 Pull Request 中说明修改原因、测试方式与未验证的部分。界面变化可附上已隐藏个人信息的截图。

## 代码导航

| 目录或文件 | 用途 |
| --- | --- |
| `src/Main.java` | 原生 Android 页面、录入与提醒设置 |
| `src/Book.java`、`src/Fuel.java` | 账本模型、单价和燃油记录 |
| `src/Store.java`、`src/Exchange.java`、`src/Tasks.java` | SQLite、备份、文件夹同步与周期任务 |
| `rust/fuel.rs`、`src/Engine.java` | 通过 JNI 调用的燃油消耗计算 |
| `tests/` | 计算、合并及原生库检查 |

## 编译与自查

按 [README 的构建说明](README.md#构建与验证) 准备工具。Windows 上可用 PowerShell 7 在仓库根目录运行以下命令，路径按本机环境调整。

```powershell
./build.ps1 -ToolsRoot 'D:\FuelLogTools' -BuildDir 'D:\FuelLogLocalBuild'
```

构建会在仓库的上一级目录生成 APK。自编译包使用本地签名，建议用独立的测试设备或模拟器验证。请勿为测试而直接卸载存有账本的应用。

安装 Python 依赖 `unicorn` 和 `pyelftools` 后，可运行 `python tests/check_apk.py ../FuelLog-1.2.0.apk` 检查 APK 内的两种原生库。

涉及计算时，可检查 300 元加油 40 升是否得到 7.50 元/升。两次加满间行驶 500 公里、累计加油 40 升时，预期为 8.00 升/百公里。涉及同步时，请检查离线新增、重复合并、删除传播及损坏备份的处理。

## 许可与隐私

本仓库使用 [GPL-3.0-only](LICENSE)。请确保你有权按项目许可证提交修改。请勿提交无权分发的文件、个人账本或生产签名材料。
