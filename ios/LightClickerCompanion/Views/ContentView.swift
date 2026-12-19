import SwiftUI

struct ContentView: View {
    var body: some View {
        TabView {
            SwitchControlGuideView()
                .tabItem {
                    Label("切换控制", systemImage: "hand.tap")
                }

            RecipePresetsView()
                .tabItem {
                    Label("参数方案", systemImage: "slider.horizontal.3")
                }

            TapTesterView()
                .tabItem {
                    Label("测速节拍", systemImage: "metronome")
                }

            PrivacyView()
                .tabItem {
                    Label("隐私说明", systemImage: "checkmark.shield")
                }
        }
    }
}
