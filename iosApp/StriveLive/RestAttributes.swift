import ActivityKit
import Foundation

/** Empty, so an update can carry everything. */
struct RestAttributes: ActivityAttributes {
    /** Kotlin's `LiveRest`, which the extension cannot see: it does not link `Shared`. */
    struct ContentState: Codable, Hashable {
        var startedAt: Date
        var endsAt: Date
        var title: String
        var over: String
        var length: String
        var workout: String
        var workoutStartedAt: Date
        var elapsed: String
        var nextLabel: String
        var next: String?
        var nextOver: String?
    }
}
