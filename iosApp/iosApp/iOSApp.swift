import ActivityKit
import SwiftUI
import Shared

@main
struct iOSApp: App {
    @Environment(\.scenePhase) private var scenePhase
    @State private var restSpikeRan = false

    init() {
        MainViewControllerKt.listenForRestTaps()
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
        .onChange(of: scenePhase, initial: true) { _, phase in
            guard phase == .active, !restSpikeRan,
                  ProcessInfo.processInfo.arguments.contains("rest-spike") else { return }
            restSpikeRan = true
            Task { await startRestSpike() }
        }
    }
}

// shortcut: starts a made-up rest by launch argument, until the real rest starts the activity (#97).
private func startRestSpike() async {
    // An activity from an earlier try would be mistaken for this one.
    for activity in Activity<RestAttributes>.activities {
        await activity.end(nil, dismissalPolicy: .immediate)
    }
    let enabled = ActivityAuthorizationInfo().areActivitiesEnabled
    let startedAt = Date()
    let endsAt = startedAt.addingTimeInterval(120)
    do {
        let activity = try Activity.request(
            attributes: RestAttributes(),
            content: ActivityContent(
                state: RestAttributes.ContentState(startedAt: startedAt, endsAt: endsAt),
                staleDate: endsAt
            ),
            pushType: nil
        )
        print("rest-spike: enabled=\(enabled) id=\(activity.id)")
    } catch {
        print("rest-spike: enabled=\(enabled) error=\(String(reflecting: error))")
    }
    // Output that does not go to a terminal is buffered, and swiping the app away would lose the line.
    fflush(stdout)
}
