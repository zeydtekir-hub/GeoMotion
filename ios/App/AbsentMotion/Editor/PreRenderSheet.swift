import AmApp
import SwiftUI

struct PreRenderSheet: View {
    let state: EditorState
    let close: () -> Void
    @Environment(\.editorScope) private var scope
    @State private var whole = false
    @State private var grab: (start: Bool, offset: CGFloat)?
    @State private var keypad: KeypadRequest?

    private var total: Int { max(Int(state.scene.lastFrame) + 1, 1) }

    private var area: KotlinIntRange {
        (whole ? nil : PreviewArea.shared.of(state: state)) ?? KotlinIntRange(start: 0, endInclusive: Int32(total - 1))
    }

    private var status: PreviewCache.PreRender {
        PreviewCache.shared.preRender(state: state, resources: (ClockKt.live(flow: state.engine.mediaRevision) as? KotlinLong)?.int64Value ?? 0)
    }

    var body: some View {
        MotionSheet(title: tr(R.prerender_area), close: close) {
            label(tr(R.prerender_area_hint), 13, Am.OnDarkDim).lineLimit(2).wide(.leading).frame(minHeight: 30)
            strip.padding(.vertical, 6)
            HStack(spacing: 8) {
                edge(tr(R.tools_start), Int(area.first)) { place(start: true, $0) }
                edge(tr(R.tools_end), Int(area.last)) { place(start: false, $0) }
            }
            HStack(spacing: 8) {
                label(tr(R.prerender_length, seconds(Int(area.last - area.first) + 1)), 14, Am.OnDark).monospacedDigit().lineLimit(1).wide(.leading)
                Press(tr(R.prerender_whole), scale: 0.96, action: showWhole) {
                    label(tr(R.prerender_whole), 13, whole ? Am.OnAccent : Am.OnDark, .bold).lineLimit(1).padding(.horizontal, 12).frame(height: 34).background(whole ? Am.Accent : Am.Field, in: Capsule())
                }
                .accessibilityAddTraits(whole ? .isSelected : [])
            }
            .frame(minHeight: 48)
            HStack(spacing: 8) {
                label(tr(R.prerender_repeat), 14, whole ? Am.OnDarkDim : Am.OnDark).lineLimit(2).wide(.leading)
                ThinSwitch(PreviewArea.shared.repeats, name: tr(R.prerender_repeat)) { PreviewArea.shared.repeats = $0 }.disabled(whole).opacity(whole ? 0.4 : 1)
            }
            .frame(minHeight: 44)
            HStack(spacing: 8) {
                if status == .ready || status == .outdated { AccentPill(tr(R.added_effect_remove), primary: false, wide: true, action: remove) }
                AccentPill(tr(R.prerender), wide: true, action: render)
            }
            .padding(.vertical, 8)
        }
        .keypad($keypad)
        .onAppear { if PreviewArea.shared.of(state: state) == nil { choose(PreviewArea.shared.suggested(state: state)) } }
    }

    private var strip: some View {
        GeometryReader { space in
            let width = max(space.size.width, 1)
            Drawing { [area, total] in $0.drawRangeStrip(range: TrimRange(startUs: Int64(area.first), endUs: Int64(area.last) + 1), durationUs: Int64(total)) }
                .contentShape(Rectangle())
                .gesture(DragGesture(minimumDistance: 0).onChanged { drag($0, width) }.onEnded { _ in grab = nil })
        }
        .environment(\.layoutDirection, .leftToRight)
        .frame(height: 52).background(Am.AccentLit.opacity(0.35)).clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
        .accessibilityElement(children: .ignore).accessibilityLabel(tr(R.prerender_length, seconds(Int(area.last - area.first) + 1)))
    }

    private func edge(_ name: String, _ frame: Int, _ move: @escaping (Int) -> Void) -> some View {
        HStack(spacing: 0) {
            Press(name + ", " + tr(R.tools_earlier), scale: 1, action: { move(frame - 1) }) { Icon(ExportIcons.shared.Prev, 18, Am.OnDark).box(44) }
            VStack(spacing: 0) {
                label(name, 11, Am.OnDarkDim).lineLimit(1)
                label(TimelineMath.shared.timecode(frame: Int32(frame), fps: state.scene.fps), 14, Am.OnDark, .bold).monospacedDigit().lineLimit(1).minimumScaleFactor(0.8)
            }
            .wide().contentShape(Rectangle()).accessibilityElement(children: .combine)
            .twoTaps {
                let fps = Float(state.scene.fps)
                keypad = numberKeys([field(name, Float(frame) / fps, "s", min: 0, max: Float(total - 1) / fps)]) { move(Int(($0[0] * fps).rounded())) }
            }
            Press(name + ", " + tr(R.tools_later), scale: 1, action: { move(frame + 1) }) { Icon(ExportIcons.shared.Next, 18, Am.OnDark).box(44) }
        }
        .frame(height: 48).background(Am.Field, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
    }

    private func seconds(_ frames: Int) -> String { String(format: "%.1f s", locale: Locale.current, Double(frames) / Double(max(state.scene.fps, 1))) }

    private func drag(_ g: DragGesture.Value, _ width: CGFloat) {
        let start = CGFloat(area.first) / CGFloat(total) * width, end = CGFloat(area.last + 1) / CGFloat(total) * width
        if grab == nil {
            let first = g.startLocation.x < (start + end) / 2, edge = first ? start : end
            grab = (first, abs(g.startLocation.x - edge) <= 36 ? edge - g.startLocation.x : 0)
        }
        guard let grab else { return }
        let at = Int(((g.location.x + grab.offset) / width * CGFloat(total)).rounded())
        place(start: grab.start, grab.start ? at : at - 1)
    }

    private func place(start: Bool, _ frame: Int) {
        let now = area, target = Int32(min(max(frame, 0), total - 1))
        whole = false
        if start { PreviewArea.shared.moveStart(state: state, area: now, frame: target) } else { PreviewArea.shared.moveEnd(state: state, area: now, frame: target) }
        guard let next = PreviewArea.shared.of(state: state) else { return }
        state.frame = start ? next.first : next.last
    }

    private func choose(_ range: KotlinIntRange) { PreviewArea.shared.choose(state: state, first: range.first, last: range.last) }

    private func showWhole() {
        whole.toggle()
        if !whole, PreviewArea.shared.of(state: state) == nil { choose(PreviewArea.shared.suggested(state: state)) }
    }

    private func remove() {
        PreviewCache.shared.remove()
        PreviewArea.shared.clear()
        toast(tr(R.preview_cache_removed))
        close()
    }

    private func render() {
        if whole { PreviewArea.shared.clear() }
        PreviewCache.shared.render(state: state, context: Desk.shared.context, scope: scope ?? ClockKt.screenScope())
        close()
    }
}
