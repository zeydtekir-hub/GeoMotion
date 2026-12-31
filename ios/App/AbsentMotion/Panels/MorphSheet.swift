import AmApp
import SwiftUI

struct MorphSheet: View {
    let state: EditorState
    let layer: Layer
    let close: () -> Void
    @State private var target: Int64?
    @State private var ms: Int32? = 1000
    @State private var travels = true
    @State private var hides = true
    @State private var busy = false

    var body: some View {
        let layers = state.scene.morphTargets(id: layer.id).reversed() as [Layer]
        let picked = target ?? layers.first?.id
        let room = state.scene.morphRoom(id: layer.id, frame: state.frame)
        let length = ms.map(frames).flatMap { $0 < room ? $0 : nil }
        MotionSheet(title: tr(R.morph_title), close: close) {
            VStack(alignment: .leading, spacing: 10) {
                heading(R.morph_into)
                ShapeRows(state: state, layers: layers, chosen: Set([picked].compactMap { $0 })) { target = $0 }
                heading(R.morph_time)
                HStack(spacing: 6) {
                    ForEach([500, 1000, 2000, 3000] as [Int32], id: \.self) { time in
                        RampChip(text: seconds(time), active: length != nil && ms == time) { ms = time }.disabled(frames(time) >= room).dimmed(frames(time) >= room)
                    }
                    RampChip(text: tr(R.morph_to_end), active: length == nil && room > 0) { ms = nil }.disabled(room == 0).dimmed(room == 0)
                }
                .frame(height: 34)
                HStack(spacing: 6) {
                    RampChip(text: tr(R.morph_travel), active: travels) { travels.toggle() }
                    RampChip(text: tr(R.morph_hide), active: hides) { hides.toggle() }
                }
                .frame(height: 34)
                label(room == 0 ? tr(R.morph_no_time) : (layer.isShapeAnimated ? tr(R.morph_next_note) + " " : "") + tr(R.morph_note), 13, room == 0 ? Am.Warning : Am.OnDarkDim).lineSpacing(1.5).wide(.leading)
                HStack(spacing: 10) {
                    DialogPill(tr(R.cancel), primary: false, editor: true, action: close).frame(maxWidth: .infinity)
                    DialogPill(tr(R.morph_apply), enabled: picked != nil && room > 0 && !busy, editor: true) {
                        if let picked { apply(picked, length ?? room) }
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .padding(.top, 8).padding(.bottom, 16)
        }
    }

    private func heading(_ text: Int32) -> some View { label(tr(text), 12, Am.OnDarkDim).lineLimit(1) }

    private func frames(_ time: Int32) -> Int32 { max(1, time * state.scene.fps / 1000) }

    private func seconds(_ time: Int32) -> String { (Double(time) / 1000).formatted(.number.precision(.fractionLength(0...1))) + " s" }

    private func apply(_ picked: Int64, _ length: Int32) {
        let wish = MorphWish(target: picked, frames: length, travels: travels, hides: hides)
        busy = true
        Task {
            defer { busy = false }
            do {
                if let problem = try await state.morphShape(id: layer.id, wish: wish) { toast(tr(problem.int32Value), long: true) } else { close() }
            } catch { toast(tr(R.morph_failed), long: true) }
        }
    }
}
