import ActivityKit
import SwiftUI
import WidgetKit

@main
struct StriveLiveBundle: WidgetBundle {
    var body: some Widget {
        RestLiveActivity()
    }
}

struct RestLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: RestAttributes.self) { context in
            text(context)
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.center) { text(context) }
            } compactLeading: {
                text(context)
            } compactTrailing: {
                text(context)
            } minimal: {
                text(context)
            }
        }
    }

    private func text(_ context: ActivityViewContext<RestAttributes>) -> Text {
        context.isStale
            ? Text("Rest over (spike)")
            : Text(timerInterval: context.state.startedAt...context.state.endsAt, countsDown: true)
    }
}
