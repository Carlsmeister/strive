import SwiftUI
import WidgetKit

typealias RestContext = ActivityViewContext<RestAttributes>

private extension RestContext {
    /** May turn true late, or not until the app opens: iOS picks when to draw again (ADR 0013). */
    var over: Bool { isStale || state.endsAt <= .now }
}

private extension RestAttributes.ContentState {
    /** A range that ends before it starts would crash the extension. */
    var span: ClosedRange<Date> { min(startedAt, endsAt)...endsAt }

    var countdown: Text { Text(timerInterval: span, countsDown: true) }

    /** The width given to the countdown: a timer writes hours from 60 minutes. A longer one shrinks. */
    var sample: String { endsAt.timeIntervalSince(startedAt) < 3600 ? "59:59" : "9:59:59" }
}

private extension View {
    /** iOS may cut an activity off at 160 points, which the lock screen's rows pass at text sizes above this one. */
    func restType() -> some View { dynamicTypeSize(...DynamicTypeSize.xLarge) }

    /** The island is black in light mode too. */
    func onIsland() -> some View { restType().environment(\.colorScheme, .dark) }

    func oneLine() -> some View { lineLimit(1).minimumScaleFactor(0.5) }

    /**
     * Lays `ended` over this view from `end` on, with no new drawing by iOS or the app: both are always there, and the mask fills by
     * itself. The bar's track lets about a third through before its start in dark mode, so six masks are what hides `ended` until then.
     * VoiceOver reads only what lies under.
     */
    func covered(from end: Date, on card: Color, by ended: some View) -> some View {
        let mask = EndMask(end: end)
        return overlay {
            ended
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(card)
                .mask { mask }.mask { mask }.mask { mask }.mask { mask }.mask { mask }.mask { mask }
                .accessibilityHidden(true)
        }
    }
}

/** A system bar, stretched over the card, that fills in the half second after `end`. Only the system's own moves without the app. */
private struct EndMask: View {
    let end: Date

    var body: some View {
        ProgressView(timerInterval: end...end.addingTimeInterval(0.5), countsDown: false) { EmptyView() } currentValueLabel: { EmptyView() }
            .progressViewStyle(.linear)
            .tint(.white)
            .scaleEffect(x: 1.1, y: 100)
    }
}

/** WO-19-counting, and WO-19-ended over it from the rest's end. */
struct RestLockScreen: View {
    let context: RestContext

    var body: some View {
        card(over: context.over)
            .covered(from: context.state.endsAt, on: .striveCard, by: card(over: true))
            .activityBackgroundTint(.striveCard)
            .restType()
    }

    private func card(over: Bool) -> some View {
        let state = context.state
        return VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                WorkoutName(name: state.workout)
                Spacer(minLength: 0)
                HStack(spacing: 4) {
                    WorkoutTime(startedAt: state.workoutStartedAt)
                    Text(state.elapsed)
                }
                .font(.footnote)
                .foregroundStyle(.striveOnSurfaceVariant)
                .layoutPriority(1)
            }
            RestRow(state: state, over: over, size: 52) {
                VStack(alignment: .leading, spacing: 0) {
                    Text(state.title).font(.subheadline.weight(.semibold)).foregroundStyle(.striveOnSurfaceVariant)
                    BigCountdown(state: state)
                }
            }
            NextLine(state: state, over: over, label: .striveOnSurfaceVariant, set: .primary)
        }
        .padding(.vertical, 14)
        .padding(.horizontal, 16)
    }
}

/** WO-20-compact and WO-20-ended, left of the camera. */
struct RestCompactLeading: View {
    let context: RestContext

    var body: some View {
        Group {
            if context.over {
                Glyph(lines: Glyph.check, size: 18).foregroundStyle(.strivePrimary)
            } else {
                Ring(state: context.state, size: 22)
            }
        }
        .accessibilityHidden(true)
        .onIsland()
    }
}

/** WO-20-compact and WO-20-ended, right of the camera. */
struct RestCompactTrailing: View {
    let context: RestContext

    var body: some View {
        Group {
            if context.over {
                Text(context.state.over).oneLine().foregroundStyle(.strivePrimary)
            } else {
                SampledTimer(timer: context.state.countdown, sample: context.state.sample)
                    .foregroundStyle(.striveTertiary)
                    .accessibilityElement()
                    .accessibilityLabel(context.state.title)
                    .accessibilityValue(context.state.countdown)
            }
        }
        .font(.subheadline.weight(.semibold))
        .onIsland()
    }
}

/** WO-20-minimal. */
struct RestMinimal: View {
    let context: RestContext

    var body: some View {
        Group {
            if context.over {
                Glyph(lines: Glyph.check, size: 18)
                    .foregroundStyle(.strivePrimary)
                    .accessibilityElement()
                    .accessibilityLabel(context.state.over)
            } else {
                Ring(state: context.state, size: 23)
                    .accessibilityElement()
                    .accessibilityLabel(context.state.title)
                    .accessibilityValue(context.state.countdown)
            }
        }
        .onIsland()
    }
}

/** WO-20-expanded's head, left of the camera. */
struct RestExpandedLeading: View {
    let context: RestContext

    var body: some View { WorkoutName(name: context.state.workout).onIsland() }
}

/** WO-20-expanded's head, right of the camera. */
struct RestExpandedTrailing: View {
    let context: RestContext

    var body: some View {
        WorkoutTime(startedAt: context.state.workoutStartedAt)
            .font(.subheadline)
            .foregroundStyle(.white.opacity(0.7))
            .frame(minHeight: 24)
            .onIsland()
    }
}

/** WO-20-expanded under its head, without its buttons (#97, part 2). */
struct RestExpandedBottom: View {
    let context: RestContext

    var body: some View {
        rows(over: context.over).covered(from: context.state.endsAt, on: .black, by: rows(over: true)).onIsland()
    }

    private func rows(over: Bool) -> some View {
        let state = context.state
        return VStack(alignment: .leading, spacing: 10) {
            RestRow(state: state, over: over, size: 48) {
                BigCountdown(state: state).foregroundStyle(.striveTertiary)
                VStack(alignment: .trailing, spacing: 0) {
                    Text(state.title)
                    Text(state.length)
                }
                .font(.footnote)
                .foregroundStyle(.white.opacity(0.7))
                .layoutPriority(1)
            }
            NextLine(state: state, over: over, label: .white.opacity(0.85), set: .white.opacity(0.85))
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

private struct WorkoutName: View {
    let name: String

    var body: some View {
        HStack(spacing: 8) {
            Glyph(lines: Glyph.lift, size: 14)
                .foregroundStyle(.striveOnPrimary)
                .frame(width: 24, height: 24)
                .background(.strivePrimary, in: .rect(cornerRadius: 6))
                .accessibilityHidden(true)
            Text(name).font(.subheadline.weight(.semibold)).lineLimit(1)
        }
    }
}

private struct WorkoutTime: View {
    let startedAt: Date

    var body: some View { SampledTimer(timer: Text(startedAt, style: .timer), sample: "9:59:59") }
}

/**
 * A timer no wider than `sample`, since a timer text takes all the width it is offered. Both shrink where there is less room, and a
 * timer longer than the sample shrinks to fit it.
 */
private struct SampledTimer: View {
    let timer: Text
    let sample: String

    var body: some View {
        Text(verbatim: sample)
            .oneLine()
            .hidden()
            .overlay(alignment: .trailing) { timer.oneLine().multilineTextAlignment(.trailing) }
            .monospacedDigit()
    }
}

private struct BigCountdown: View {
    let state: RestAttributes.ContentState

    var body: some View { state.countdown.font(.largeTitle.weight(.semibold)).monospacedDigit().oneLine() }
}

/** The system's own ring: only that moves without the app, a drawn one would stand still. */
private struct Ring: View {
    let state: RestAttributes.ContentState
    let size: CGFloat

    var body: some View {
        ProgressView(timerInterval: state.span, countsDown: true) { EmptyView() } currentValueLabel: { EmptyView() }
            .progressViewStyle(.circular)
            .tint(.striveTertiary)
            .frame(width: size, height: size)
    }
}

/** The ring with `counting` beside it, or the check in the same space, so that nothing else on the card moves at the rest's end. */
private struct RestRow<Counting: View>: View {
    let state: RestAttributes.ContentState
    let over: Bool
    let size: CGFloat
    @ViewBuilder let counting: Counting

    var body: some View {
        let running = HStack(spacing: 14) {
            Ring(state: state, size: size).accessibilityHidden(true)
            counting
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        if over {
            running.hidden().overlay(alignment: .leading) { RestOver(over: state.over, size: size) }
        } else {
            running
        }
    }
}

private struct RestOver: View {
    let over: String
    let size: CGFloat

    var body: some View {
        HStack(spacing: 14) {
            Circle()
                // Inside its box, as WO-19-ended draws it.
                .inset(by: size / 12)
                .strokeBorder(lineWidth: size / 10)
                .frame(width: size, height: size)
                .overlay { Glyph(lines: Glyph.check, size: 22) }
                .accessibilityHidden(true)
            Text(over).font(.largeTitle.weight(.semibold)).oneLine()
        }
        .foregroundStyle(.strivePrimary)
    }
}

/** The next set; nothing when none is left. */
private struct NextLine: View {
    let state: RestAttributes.ContentState
    let over: Bool
    let label: Color
    let set: Color

    var body: some View {
        if let next = over ? state.nextOver : state.next {
            (Text(state.nextLabel).foregroundStyle(label) + Text(verbatim: " " + next).foregroundStyle(set))
                .font(.subheadline)
                .lineLimit(1)
                // A long exercise name gives way before the set's values, which come last.
                .truncationMode(.middle)
        }
    }
}

/** One of the app's icons, the lines of its path in Icons.kt: 24 × 24, stroke 2, round. */
private struct Glyph: View {
    static let lift: [[(Double, Double)]] = [
        [(6, 7), (6, 17)], [(18, 7), (18, 17)], [(3, 10), (3, 14)], [(21, 10), (21, 14)], [(6, 12), (18, 12)],
    ]
    static let check: [[(Double, Double)]] = [[(5, 12.5), (9.5, 17), (19, 7.5)]]

    let lines: [[(Double, Double)]]
    let size: CGFloat

    var body: some View {
        Path { path in
            for line in lines { path.addLines(line.map { CGPoint(x: $0.0, y: $0.1) }) }
        }
        .applying(CGAffineTransform(scaleX: size / 24, y: size / 24))
        .stroke(style: StrokeStyle(lineWidth: size / 12, lineCap: .round, lineJoin: .round))
        .frame(width: size, height: size)
    }
}
