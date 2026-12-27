import SwiftUI
import WidgetKit

@main
struct StriveLiveBundle: WidgetBundle {
    var body: some Widget {
        RestLiveActivity()
    }
}

struct RestLiveActivity: Widget {
    /** The app opens the workout on any URL. */
    private let workout = URL(string: "strive://workout")

    var body: some WidgetConfiguration {
        ActivityConfiguration(for: RestAttributes.self) { context in
            RestLockScreen(context: context).widgetURL(workout)
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) { RestExpandedLeading(context: context) }
                DynamicIslandExpandedRegion(.trailing) { RestExpandedTrailing(context: context) }
                DynamicIslandExpandedRegion(.bottom) { RestExpandedBottom(context: context) }
            } compactLeading: {
                RestCompactLeading(context: context)
            } compactTrailing: {
                RestCompactTrailing(context: context)
            } minimal: {
                RestMinimal(context: context)
            }
            .widgetURL(workout)
        }
    }
}
