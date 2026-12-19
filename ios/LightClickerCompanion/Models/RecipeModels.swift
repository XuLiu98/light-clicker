import Foundation

struct ClickRecipe: Identifiable, Codable, Equatable {
    var id: UUID = UUID()
    var name: String
    var pointCount: Int
    var intervalMs: Int
    var pressDurationMs: Int
    var repeatCycles: Int
    var randomJitterEnabled: Bool

    var clicksPerSecond: Double {
        let cycleMs = max(30, intervalMs + pressDurationMs)
        return 1000.0 / Double(cycleMs)
    }

    var estimatedTotalSeconds: Double {
        let totalTaps = max(1, pointCount * repeatCycles)
        let perTapSec = Double(max(30, intervalMs + pressDurationMs)) / 1000.0
        return Double(totalTaps) * perTapSec
    }

    /// iOS 切换控制单次手势建议录制时长（秒）上限约 10 秒左右最稳定
    var recommendedGestureTaps: Int {
        let perTapSec = Double(max(100, intervalMs + pressDurationMs)) / 1000.0
        return min(10, max(1, Int(8.0 / perTapSec)))
    }
}

final class LocalPresetStore: ObservableObject {
    @Published var recipes: [ClickRecipe] = [] {
        didSet { persist() }
    }

    @Published var completedSteps: Set<Int> = [] {
        didSet {
            UserDefaults.standard.set(Array(completedSteps), forKey: stepsKey)
        }
    }

    private let recipesKey = "light_clicker_ios_recipes_v1"
    private let stepsKey = "light_clicker_ios_guide_steps_v1"

    init() {
        load()
    }

    func add(_ recipe: ClickRecipe) {
        recipes.insert(sanitized(recipe), at: 0)
    }

    func update(_ recipe: ClickRecipe) {
        guard let idx = recipes.firstIndex(where: { $0.id == recipe.id }) else { return }
        recipes[idx] = sanitized(recipe)
    }

    func delete(at offsets: IndexSet) {
        recipes.remove(atOffsets: offsets)
        if recipes.isEmpty {
            recipes = Self.defaults
        }
    }

    func toggleStep(_ index: Int) {
        if completedSteps.contains(index) {
            completedSteps.remove(index)
        } else {
            completedSteps.insert(index)
        }
    }

    func resetSteps() {
        completedSteps.removeAll()
    }

    private func sanitized(_ r: ClickRecipe) -> ClickRecipe {
        ClickRecipe(
            id: r.id,
            name: r.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "未命名方案" : String(r.name.prefix(24)),
            pointCount: min(max(r.pointCount, 1), 20),
            intervalMs: min(max(r.intervalMs, 30), 600_000),
            pressDurationMs: min(max(r.pressDurationMs, 10), 5_000),
            repeatCycles: min(max(r.repeatCycles, 1), 99_999),
            randomJitterEnabled: r.randomJitterEnabled
        )
    }

    private func load() {
        if let savedSteps = UserDefaults.standard.array(forKey: stepsKey) as? [Int] {
            completedSteps = Set(savedSteps)
        }
        guard let data = UserDefaults.standard.data(forKey: recipesKey),
              let decoded = try? JSONDecoder().decode([ClickRecipe].self, from: data),
              !decoded.isEmpty else {
            recipes = Self.defaults
            return
        }
        recipes = decoded
    }

    private func persist() {
        guard let data = try? JSONEncoder().encode(recipes) else { return }
        UserDefaults.standard.set(data, forKey: recipesKey)
    }

    static let defaults: [ClickRecipe] = [
        ClickRecipe(
            name: "单点慢速 · 通用",
            pointCount: 1,
            intervalMs: 500,
            pressDurationMs: 50,
            repeatCycles: 100,
            randomJitterEnabled: false
        ),
        ClickRecipe(
            name: "双点轮流 · 示例",
            pointCount: 2,
            intervalMs: 700,
            pressDurationMs: 60,
            repeatCycles: 50,
            randomJitterEnabled: true
        )
    ]
}
