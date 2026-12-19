import SwiftUI
import UIKit

private struct GuideStep: Identifiable {
    let id: Int
    let title: String
    let detail: String
}

struct SwitchControlGuideView: View {
    @EnvironmentObject private var store: LocalPresetStore

    private let steps: [GuideStep] = [
        GuideStep(
            id: 1,
            title: "添加「切换」：选择全屏幕",
            detail: "打开系统「设置 → 辅助功能 → 切换控制 → 切换 → 添加新切换 → 屏幕 → 全屏幕 → 轻点」"
        ),
        GuideStep(
            id: 2,
            title: "新建「方案」并录制手势",
            detail: "返回「切换控制 → 方案 → 创建新方案」，命名后点「分配切换 → 全屏幕 → 自定手势」，按目标位置点按录制（可用“测速节拍”页辅助掌握间隔）。"
        ),
        GuideStep(
            id: 3,
            title: "设定「启动方案」",
            detail: "回到「方案 → 启动方案」，选中刚创建的方案，这样开启切换控制就会执行该手势。"
        ),
        GuideStep(
            id: 4,
            title: "开启辅助功能快捷键",
            detail: "前往「设置 → 辅助功能 → 辅助功能快捷键」，勾选「切换控制」。之后连按三下侧边键即可随时开启或关闭！"
        ),
        GuideStep(
            id: 5,
            title: "在目标 App 中触发与停止",
            detail: "切换到目标界面，连按三下侧边键开启，每点一下屏幕即按录制手势执行一次；连续点按可排队循环执行，再次连按三下侧边键立即停止。"
        )
    ]

    var body: some View {
        NavigationStack {
            List {
                Section {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack(spacing: 8) {
                            Image(systemName: "info.circle.fill")
                                .foregroundStyle(.teal)
                            Text("为什么 iOS 需要用系统「切换控制」？")
                                .font(.headline)
                        }
                        Text("苹果 iOS 安全沙盒严禁任何第三方 App 在其他应用上方显示悬浮窗或模拟全局点击。因此，真正安全、免费、零广告、纯离线的跨 App 连点方式，是使用苹果官方内置的「切换控制」手势方案。")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .lineSpacing(3)
                    }
                    .padding(.vertical, 4)
                }

                Section {
                    ForEach(steps) { step in
                        Button {
                            store.toggleStep(step.id)
                        } label: {
                            HStack(alignment: .top, spacing: 12) {
                                Image(systemName: store.completedSteps.contains(step.id) ? "checkmark.circle.fill" : "circle")
                                    .font(.title3)
                                    .foregroundStyle(store.completedSteps.contains(step.id) ? .teal : .secondary)
                                    .padding(.top, 2)

                                VStack(alignment: .leading, spacing: 4) {
                                    Text("第 \(step.id) 步 · \(step.title)")
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.primary)
                                        .strikethrough(store.completedSteps.contains(step.id))
                                    Text(step.detail)
                                        .font(.footnote)
                                        .foregroundStyle(.secondary)
                                        .lineSpacing(2)
                                }
                            }
                            .padding(.vertical, 4)
                        }
                    }
                } header: {
                    HStack {
                        Text("配置清单（\(store.completedSteps.count)/\(steps.count)）")
                        Spacer()
                        if !store.completedSteps.isEmpty {
                            Button("重置") { store.resetSteps() }
                                .font(.caption)
                        }
                    }
                }

                Section("快捷操作") {
                    Button {
                        if let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        }
                    } label: {
                        Label("打开系统设置", systemImage: "gear")
                    }
                }
            }
            .navigationTitle("切换控制指南")
        }
    }
}
