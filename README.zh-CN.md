# BeaRerM

Android 基带 QoS 探针。直接通过 AT 通道从调制解调器读取网络实际分配给每张 SIM 卡的 EPS / 5GS 承载 QoS 参数。

[English](README.md) | 简体中文

| 探测中 | 结果 |
| --- | --- |
| ![探测过程视图](docs/probing.png) | ![结果视图](docs/result.png) |

BeaRerM 按 SIM 卡分别报告：

- QCI（5G SA 下为 5QI）
- APN-AMBR 下行与上行
- APN 名称
- PDP 上下文 id（cid）
- EPS 承载 id
- 无线接入技术
- 注册状态

每张 SIM 卡显示一张卡片，带有按颜色区分的 QCI 徽章，并以通俗语言说明该 QCI 值的含义。

## 为什么做这个

Android 的公开电话 API 不暴露 QCI。

在联发科平台上情况更糟：`dumpsys telephony.registry` 和 `dumpsys phone` 的输出里根本没有任何 QoS 字段——用 `qci`、`5qi`、`EpsQos`、`QosBearerSession`、`DefaultQos` 去 grep，结果为零。

Cellular-Z、Cellular Pro 这类常见的信号分析应用是通过高通 DIAG 接口拿到这些字段的，而联发科芯片上根本不存在该接口。在 MTK 上它们会静默退回到纯 API 模式，QCI 字段始终为空。

所以在联发科手机上，唯一能读到真实值的办法就是直接与调制解调器对话。

## 工作原理

应用的清单中**没有声明任何 Android 权限**，全部数据都经由 `su` 获取。

### 寻找调制解调器

各家的 AT 设备路径并不统一，所以探测过程会自己找。它遍历一个候选列表，对每个存在的节点发一条裸 `AT`，采用第一个回 `OK` 的节点，并把结果缓存进 `SharedPreferences`，之后就不再扫描。

| 厂商 | 尝试的候选路径 |
| --- | --- |
| 联发科（CCCI） | `/dev/ttyC0`、`ttyC1`、`ttyC3`、`ttyC5`、`ttyC6` |
| 高通 | `/dev/smd7`、`smd8`、`smd11`、`at_usb0`、`at_mdm0` |
| 三星与 USB-CDC | `/dev/ttyACM0`、`ttyACM1`、`ttyACM2` |
| 展锐 | `/dev/stty_lte0`、`stty_lte1` |
| 其它 | `/dev/ttyUSB0`、`ttyUSB2`、`ttyGS0` |

已被 RIL 守护进程占用的节点打不开，会自动跳过。在测试设备上 `/dev/ttyC2` 被 `mtkfusionrild` 占用，而 `/dev/ttyC0` 空闲。

如果没有任何节点应答，应用会明确说明并列出所有尝试过的路径，而不是给一个空白界面。为什么某些硬件上必然是这个结果，见[兼容性](#兼容性与限制)。

### 查询命令

全部是标准的 3GPP TS 27.007，任何支持 AT 的调制解调器都认：

| 命令 | 用途 |
| --- | --- |
| `+COPS?` | 已注册的 PLMN 与接入技术码 |
| `+CEREG?` | 注册状态 |
| `+CGDCONT?` | 已定义的 PDP 上下文，给出 cid 列表 |
| `+CGCONTRDP` | 动态上下文参数，含 EPS 承载 id |
| `+CGEQOSRDP=<cid>` | 网络分配的 EPS QoS：QCI/5QI 以及 GBR/MBR/APN-AMBR |

### 读取第二张卡

| 命令 | 用途 |
| --- | --- |
| `+ESUO=<n>` | 联发科私有命令。把 AT 通道绑定到某个协议栈，4 = SIM1，5 = SIM2。查询形式为 `+ESUO?`，测试形式返回范围 `(4-5)`。 |

这条是厂商专属的，因此被当作可选能力处理。探测会先发 `AT+ESUO=?`：调制解调器认这条命令就读取两个协议栈，不认就按单协议栈查询一次。无论哪种情况，工具的其余行为完全一致。

### 实现要点

以下几点都不直观，实际调试时花了不少时间：

- **`+ESUO` 的作用域是会话级的。** 它必须与后续查询处于同一个 `exec 3<>` 会话内。单独发一次是无效的，因为每次打开都是一个全新的会话。
- **cid 编号并不稳定。** 同一张 SIM 卡单卡时其上网 APN 的 cid 是 2，插入第二张卡之后变成了 0。务必用 `+CGDCONT?` 枚举，切勿硬编码。
- **`+CGEQOSRDP` 必须带参数。** 不带参数时在该通道上只返回一个空的 `OK`，必须提供 cid。
- 探测结束后会恢复 `+ESUO=4`，使调制解调器保持原样。
- 全程只使用只读查询，不对调制解调器做任何修改。节点以读写方式打开只是因为写入命令需要如此，但没有任何一条命令会改变状态。

## 环境要求

- 已 root 的 Android，且 `su` 可用（开发时基于 Magisk）。
- 调制解调器向应用处理器暴露了 AT 字符设备。这是真正的硬性条件，而且并非所有机型都满足，详见[兼容性](#兼容性与限制)。
- Android 8.0（API 26）或更高版本。

## 构建

不用 Gradle，不用 androidx，完全没有第三方依赖——只链接 `android.jar`。

```sh
./build.sh
```

需要 Android SDK（build-tools 以及任一平台的 `android.jar`）和 JDK。流程为：`aapt2 compile`、`aapt2 link`、`javac`、`d8`、`zipalign`、`apksigner`。

脚本首次运行时会在 `.keystore.jks` 生成签名密钥。请保留该文件——只有用同一个密钥才能覆盖安装升级。不要把它提交到版本库。

产物是 `BeaRerM.apk`，小于 30 KB。

GitHub Actions 会在推送到 `main`、针对 `main` 的 Pull Request 时自动构建，也可在 Actions 页面手动运行。完成后下载 `BeaRerM-android-apks` 构建产物，其中包含 `BeaRerM-armv7.apk`、`BeaRerM-arm64-v8a.apk` 和 `BeaRerM-universal.apk`。由于应用不包含 native 库，三个文件内容相同，均可安装在 ARMv7 和 ARM64 设备上。CI 每次运行都会生成临时签名密钥，因此不同运行生成的 APK 不能覆盖升级之前由其他密钥签名的安装。

## 安装

```sh
adb push BeaRerM.apk /data/local/tmp/
adb shell "su 0 sh -c 'pm install -r -t /data/local/tmp/BeaRerM.apk'"
```

## 结果解读

- **QCI 6、8、9** 都属于上网用的默认承载类别。它们的分组时延预算（300 ms）和分组误码丢失率（1e-6）完全相同，唯一区别是调度优先级，而这只在小区拥塞时才起作用。9 是基础档，8 是中档，6 是高档。
- **QCI 5** 是 IMS 信令，与数据速率无关。
- **QCI 1** 是会话语音，属于 GBR 承载，只在 VoLTE 通话进行时才会出现。
- **GBR 与 MBR 字段为空** 表示该承载是非 GBR（尽力而为）。
- **APN-AMBR** 是该 APN 的聚合速率硬上限。在网络不拥塞时，它对峰值吞吐的限制比 QCI 更明显。
- **QCI 和 AMBR 属于签约数据**，保存在核心网中（EPC 上是 HSS，5GC 上是 UDM）。终端只能读取，无法修改。

`+COPS?` 返回的接入技术码：

| 码值 | 含义 |
| --- | --- |
| 7 | LTE |
| 11 | NR 接入 5G 核心网（真正的 5G SA） |
| 13 | E-UTRA-NR 双连接（5G NSA，核心网仍是 EPC） |

在 SA 下，该 QoS 参数的正式名称是 5QI 而不是 QCI。

## 疑难排查

**`java.io.IOException: Cannot run program "su": error=13, Permission denied`，且日志中没有 SELinux avc 拒绝记录。**

这通常表示 Magisk Delta / Kitsune 运行在 SuList 模式（Magisk 设置表中 `sulist=1`）。在 SuList 模式下，只有白名单内的应用才能看到 `su`。解决办法：在 Magisk 应用的超级用户界面中添加本应用。用 `magisk --sqlite` 直接往 `sulist` 表写入记录同样有效，但守护进程会把列表缓存在内存中，因此需要重启后才生效。

**MIUI / HyperOS 报 `INSTALL_FAILED_USER_RESTRICTED`。**

MIUI 与 HyperOS 可能拒绝 `adb install`。改为把 APK 推到 `/data/local/tmp`，再以 root 身份安装：

```sh
adb shell "su 0 sh -c 'pm install -r -t /data/local/tmp/BeaRerM.apk'"
```

**找不到任何 AT 通道。**

列出设备上实际存在的全部串口节点：

```sh
adb shell "su 0 sh -c 'ls /dev/ | grep -E \"^(tty|smd|at_|stty)\"'"
```

如果出现了应用没有尝试的节点，请带上这份清单和你的芯片型号提一个 issue。注意 MagiskSU 会吞掉命令行中任何位置上看起来像选项的参数，所以务必把整条命令包在 `sh -c` 里。

## 兼容性与限制

提 bug 之前请先读这一节：**这个工具能不能用，取决于你的调制解调器，而不是这个应用。** 它需要一个向应用处理器暴露的 AT 字符设备，而并非每台手机都有。

| 平台 | 预期 |
| --- | --- |
| 联发科 | 可用。已在 MT6895 上验证，含通过 `+ESUO` 读取双卡。 |
| 展锐、较老的高通、部分三星 | 有可能。这些平台历来会暴露 AT 节点，候选列表也涵盖了常见路径，但均未在此验证。 |
| 较新的高通 | 大概率不可用。不少现代骁龙机型根本不向 AP 暴露原始 AT 接口，调制解调器只能通过 QMI/QRTR 或 DIAG 访问。如果没有任何节点应答，几乎肯定就是这个原因，再怎么猜节点路径也没用。 |

已验证的配置：小米手机，主板代号 `rubens`，联发科 MT6895（天玑 7200-Ultra），Android 13，MIUI 14（`V14.0.10.0.TLNCNXM`），Magisk Delta 26401，双卡，中国移动 + 中国联通。该行以外的内容均未经验证。

其它限制：

- **必须 root。** 没有基于权限的降级方案，因为在这个平台上这些值不由任何 Android API 暴露。Android 12 引入了 `QosCallback` 与 `EpsBearerQosSessionAttributes.getQosIdentifier()`，但它要求套接字绑定到蜂窝网络并有足够的 HAL 支持，实际实现覆盖面不足以依赖，因此本项目没有使用。
- **双卡依赖 `+ESUO`**，而它是联发科私有命令。在其它平台上探测会退回到只读单个协议栈，通常意味着只有 SIM1。
- **QCI 与 AMBR 天生只读。** 它们是存放在核心网侧的签约数据，这里的任何东西都无法改变你的档位。
- 欢迎提交其它芯片平台的反馈，尤其是哪些路径应答了、哪些没有。

## 许可证

[MIT + NO CLAUDE License (MITNC-1.0)](LICENSE)。
