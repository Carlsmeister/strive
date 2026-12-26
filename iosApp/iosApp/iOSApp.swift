import SwiftUI
import Shared

@main
struct iOSApp: App {
    private let rests = RestActivities()

    #if DEBUG
    private static let staged = ProcessInfo.processInfo.arguments.contains("rest-board")
    @Environment(\.scenePhase) private var scenePhase
    @State private var boardShown = false
    #endif

    init() {
        MainViewControllerKt.listenForRestTaps()
        #if DEBUG
        // The rest's owner would end what the board shows.
        if Self.staged { return }
        #endif
        MainViewControllerKt.showRestsOn(live: rests)
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
                .onOpenURL { _ in MainViewControllerKt.openWorkout() }
        }
        #if DEBUG
        // iOS starts an activity only while the app is in front.
        .onChange(of: scenePhase, initial: true) { _, phase in
            guard Self.staged, phase == .active, !boardShown else { return }
            boardShown = true
            rests.show(rest: .board)
        }
        #endif
    }
}

#if DEBUG
private extension LiveRest {
    /** The rest the boards WO-19 and WO-20 draw. */
    static var board: LiveRest {
        let now = Date().timeIntervalSince1970
        return LiveRest(
            startedAt: now - 17, endsAt: now + 103, title: "Rest", over: "Rest over", length: "of 2:00",
            workout: "Push A", workoutStartedAt: now - 1453, elapsed: "elapsed",
            nextLabel: "Next:", next: "Bench Press BB · 82.5 × 8", nextOver: "Bench Press BB · set 2"
        )
    }
}
#endif
