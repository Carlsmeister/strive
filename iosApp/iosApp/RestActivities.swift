import ActivityKit
import Foundation
import Shared

/** The rest's Live Activity. Its calls may come on any thread and are carried out one at a time, in order. */
final class RestActivities: LiveRests {
    private let (calls, feed) = AsyncStream.makeStream(of: RestAttributes.ContentState?.self)

    init() {
        Task { [calls] in for await state in calls { await Self.carryOut(state) } }
    }

    func show(rest: LiveRest) { feed.yield(RestAttributes.ContentState(rest)) }

    func end() { feed.yield(nil) }

    private static func carryOut(_ state: RestAttributes.ContentState?) async {
        let running = Activity<RestAttributes>.activities
        guard let state else {
            for activity in running { await activity.end(nil, dismissalPolicy: .immediate) }
            return
        }
        // Stale once the card has changed by itself: what is left to redraw is the small island and what VoiceOver reads (ADR 0013).
        let content = ActivityContent(state: state, staleDate: state.endsAt.addingTimeInterval(1))
        if let activity = running.first(where: { $0.activityState == .active || $0.activityState == .stale }) {
            await activity.update(content)
        } else {
            // Refused when Live Activities are off for Strive, when the app has left the front, and when the phone has too many.
            // The notification then stands alone until the app hands over a new notice.
            _ = try? Activity.request(attributes: RestAttributes(), content: content, pushType: nil)
        }
    }
}

extension RestAttributes.ContentState {
    init(_ rest: LiveRest) {
        self.init(
            startedAt: Date(timeIntervalSince1970: rest.startedAt),
            endsAt: Date(timeIntervalSince1970: rest.endsAt),
            title: rest.title,
            over: rest.over,
            length: rest.length,
            workout: rest.workout,
            workoutStartedAt: Date(timeIntervalSince1970: rest.workoutStartedAt),
            elapsed: rest.elapsed,
            nextLabel: rest.nextLabel,
            next: rest.next,
            nextOver: rest.nextOver
        )
    }
}
