import SwiftUI

struct PrivacyView: View {
    var body: some View {
        NavigationStack {
            List {
                Section("隐私与权限承诺") {
                    PrivacyRow(icon: "wifi.slash", title: "纯离线运行", detail: "本 App 不包含任何网络请求代码，不内置广告、统计或第三方 SDK。")
                    PrivacyRow(icon: "lock.shield", title: "零系统敏感权限", detail: "不申请相机、定位、通讯录、照片、麦克风或通知权限。")
                    PrivacyRow(icon: "internaldrive", title: "仅本地存储", detail: "所有参数预设与配置清单进度仅存储在当前设备的 UserDefaults 中。")
                }

                Section("平台说明") {
                    Text("iOS 版本定位为「切换控制伴侣应用」，提供参数计算、节奏测试及官方配置指引。如需在手机其他应用内自动模拟多点连点，安卓设备可直接安装本项目的「轻点连点器」APK；iPhone 设备可按「切换控制」标签页的步骤使用苹果系统自带功能实现。")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                        .lineSpacing(3)
                }
            }
            .navigationTitle("隐私说明")
        }
    }
}

private struct PrivacyRow: View {
    let icon: String
    let title: String
    let detail: String

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: icon)
                .foregroundStyle(.teal)
                .font(.title3)
                .frame(width: 28)
            VStack(alignment: .leading, spacing: 4) {
                Text(title)
                    .font(.subheadline.weight(.semibold))
                Text(detail)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, 4)
    }
}
