import SwiftUI

@main
struct LightClickerApp: App {
    @StateObject private var store = LocalPresetStore()

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(store)
                .tint(Color(red: 0.05, green: 0.58, blue: 0.53))
        }
    }
}
