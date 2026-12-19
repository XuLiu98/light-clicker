import SwiftUI

struct RecipePresetsView: View {
    @EnvironmentObject private var store: LocalPresetStore
    @State private var showingEditor = false
    @State private var editingRecipe: ClickRecipe?

    var body: some View {
        NavigationStack {
            List {
                Section {
                    ForEach(store.recipes) { recipe in
                        Button {
                            editingRecipe = recipe
                            showingEditor = true
                        } label: {
                            VStack(alignment: .leading, spacing: 6) {
                                HStack {
                                    Text(recipe.name)
                                        .font(.headline)
                                        .foregroundStyle(.primary)
                                    Spacer()
                                    if recipe.randomJitterEnabled {
                                        Text("随机节奏")
                                            .font(.caption2.weight(.semibold))
                                            .padding(.horizontal, 8)
                                            .padding(.vertical, 2)
                                            .background(Color.teal.opacity(0.14))
                                            .foregroundStyle(.teal)
                                            .clipShape(Capsule())
                                    }
                                }

                                Text("\(recipe.pointCount) 个点位 · 间隔 \(recipe.intervalMs)ms · 按压 \(recipe.pressDurationMs)ms · \(recipe.repeatCycles) 轮")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)

                                Text(String(format: "约 %.1f 次/秒 · 预计总耗时 %.0f 秒 · 单次手势建议录制 %d 次点击", recipe.clicksPerSecond, recipe.estimatedTotalSeconds, recipe.recommendedGestureTaps))
                                    .font(.caption2)
                                    .foregroundStyle(.teal)
                            }
                            .padding(.vertical, 4)
                        }
                    }
                    .onDelete(perform: store.delete)
                } header: {
                    Text("本地预设（仅保存在本机，不联网）")
                } footer: {
                    Text("提示：iOS 切换控制录制自定手势时，建议每次录制 5~10 次连点并留好节奏，可减少手动触发次数。")
                }
            }
            .navigationTitle("参数方案")
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button {
                        editingRecipe = nil
                        showingEditor = true
                    } label: {
                        Image(systemName: "plus")
                    }
                }
            }
            .sheet(isPresented: $showingEditor) {
                RecipeEditorSheet(existing: editingRecipe) { saved in
                    if editingRecipe == nil {
                        store.add(saved)
                    } else {
                        store.update(saved)
                    }
                }
            }
        }
    }
}

private struct RecipeEditorSheet: View {
    let existing: ClickRecipe?
    let onSave: (ClickRecipe) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var name: String = ""
    @State private var pointCount: Int = 1
    @State private var intervalMs: Int = 500
    @State private var pressDurationMs: Int = 50
    @State private var repeatCycles: Int = 100
    @State private var randomJitterEnabled: Bool = false

    var body: some View {
        NavigationStack {
            Form {
                Section("基本信息") {
                    TextField("方案名称", text: $name)
                    Stepper("点位数量：\(pointCount)", value: $pointCount, in: 1...20)
                }

                Section("时间与次数") {
                    Stepper("点击间隔：\(intervalMs) ms", value: $intervalMs, in: 30...10000, step: 50)
                    Stepper("按压时长：\(pressDurationMs) ms", value: $pressDurationMs, in: 10...2000, step: 10)
                    Stepper("循环轮次：\(repeatCycles) 轮", value: $repeatCycles, in: 1...10000, step: 10)
                    Toggle("记录随机节奏提示", isOn: $randomJitterEnabled)
                }
            }
            .navigationTitle(existing == nil ? "新建方案" : "编辑方案")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        let result = ClickRecipe(
                            id: existing?.id ?? UUID(),
                            name: name,
                            pointCount: pointCount,
                            intervalMs: intervalMs,
                            pressDurationMs: pressDurationMs,
                            repeatCycles: repeatCycles,
                            randomJitterEnabled: randomJitterEnabled
                        )
                        onSave(result)
                        dismiss()
                    }
                }
            }
            .onAppear {
                if let e = existing {
                    name = e.name
                    pointCount = e.pointCount
                    intervalMs = e.intervalMs
                    pressDurationMs = e.pressDurationMs
                    repeatCycles = e.repeatCycles
                    randomJitterEnabled = e.randomJitterEnabled
                }
            }
        }
    }
}
