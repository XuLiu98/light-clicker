import SwiftUI

struct TapTesterView: View {
    @State private var tapTimestamps: [Date] = []
    @State private var totalTaps: Int = 0
    @State private var lastIntervalMs: Int = 0

    @State private var metronomeIntervalMs: Double = 500
    @State private var metronomeRunning: Bool = false
    @State private var pulseOn: Bool = false
    @State private var metronomeTimer: Timer?

    private var avgIntervalMs: Int {
        guard tapTimestamps.count >= 2 else { return 0 }
        let span = tapTimestamps.last!.timeIntervalSince(tapTimestamps.first!)
        let avg = (span / Double(tapTimestamps.count - 1)) * 1000.0
        return Int(avg.rounded())
    }

    private var currentCPS: Double {
        guard tapTimestamps.count >= 2 else { return 0 }
        let span = tapTimestamps.last!.timeIntervalSince(tapTimestamps.first!)
        guard span > 0.05 else { return 0 }
        return Double(tapTimestamps.count - 1) / span
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 18) {
                HStack(spacing: 12) {
                    StatCard(title: "总点击", value: "\(totalTaps)")
                    StatCard(title: "平均间隔", value: avgIntervalMs > 0 ? "\(avgIntervalMs)ms" : "--")
                    StatCard(title: "速度", value: currentCPS > 0 ? String(format: "%.1f/s", currentCPS) : "--")
                }

                Button {
                    recordTap()
                } label: {
                    VStack(spacing: 10) {
                        Image(systemName: "target")
                            .font(.system(size: 46, weight: .semibold))
                        Text("点击这里测试节奏 / 校验切换控制")
                            .font(.headline)
                        Text(lastIntervalMs > 0 ? "上次间隔：\(lastIntervalMs) ms" : "连续点击 2 次以上计算间隔")
                            .font(.footnote)
                            .opacity(0.85)
                    }
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 220)
                    .background(
                        RoundedRectangle(cornerRadius: 24, style: .continuous)
                            .fill(pulseOn ? Color.green : Color.teal)
                    )
                }
                .buttonStyle(.plain)

                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        Text("视觉节拍器")
                            .font(.headline)
                        Spacer()
                        Text("\(Int(metronomeIntervalMs)) ms")
                            .font(.subheadline.monospacedDigit().weight(.semibold))
                            .foregroundStyle(.teal)
                    }

                    Slider(value: $metronomeIntervalMs, in: 150...2000, step: 50) { _ in
                        if metronomeRunning {
                            stopMetronome()
                            startMetronome()
                        }
                    }

                    HStack(spacing: 12) {
                        Button(metronomeRunning ? "停止节拍" : "启动节拍") {
                            if metronomeRunning {
                                stopMetronome()
                            } else {
                                startMetronome()
                            }
                        }
                        .buttonStyle(.borderedProminent)

                        Button("清零统计") {
                            tapTimestamps.removeAll()
                            totalTaps = 0
                            lastIntervalMs = 0
                        }
                        .buttonStyle(.bordered)
                    }
                }
                .padding(16)
                .background(
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .fill(Color(.secondarySystemGroupedBackground))
                )

                Spacer()
            }
            .padding(18)
            .background(Color(.systemGroupedBackground))
            .navigationTitle("测速与节拍")
            .onDisappear { stopMetronome() }
        }
    }

    private func recordTap() {
        let now = Date()
        if let prev = tapTimestamps.last {
            lastIntervalMs = Int((now.timeIntervalSince(prev) * 1000.0).rounded())
        }
        tapTimestamps.append(now)
        if tapTimestamps.count > 20 {
            tapTimestamps.removeFirst()
        }
        totalTaps += 1
    }

    private func startMetronome() {
        metronomeRunning = true
        let sec = max(0.15, metronomeIntervalMs / 1000.0)
        triggerPulse()
        metronomeTimer = Timer.scheduledTimer(withTimeInterval: sec, repeats: true) { _ in
            triggerPulse()
        }
    }

    private func stopMetronome() {
        metronomeTimer?.invalidate()
        metronomeTimer = nil
        metronomeRunning = false
        pulseOn = false
    }

    private func triggerPulse() {
        withAnimation(.easeOut(duration: 0.08)) { pulseOn = true }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) {
            withAnimation(.easeIn(duration: 0.1)) { pulseOn = false }
        }
    }
}

private struct StatCard: View {
    let title: String
    let value: String

    var body: some View {
        VStack(spacing: 4) {
            Text(title)
                .font(.caption)
                .foregroundStyle(.secondary)
            Text(value)
                .font(.title3.monospacedDigit().weight(.bold))
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 12)
        .background(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(Color(.secondarySystemGroupedBackground))
        )
    }
}
