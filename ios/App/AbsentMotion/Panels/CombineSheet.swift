import AmApp
import SwiftUI

struct CombineSheet: View {
    let state: EditorState
    let close: () -> Void
    @State private var chosen: Set<Int64>
    @State private var how = ShapeCombine.unite
    @State private var busy = false

    init(state: EditorState, ids: Set<Int64>, close: @escaping () -> Void) {
        self.state = state
        self.close = close
        _chosen = State(initialValue: ids)
    }

    var body: some View {
        let layers = state.scene.combinePartners(), picked = layers.filter { chosen.contains($0.id) }
        MotionSheet(title: tr(R.combine_title), close: close) {
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 8) { ForEach(ShapeCombine.entries, id: \.self) { way($0) } }
                label(tr(how.note), 13, Am.OnDark).lineLimit(2).wide(.leading)
                label(tr(R.combine_pick), 12, Am.OnDarkDim).lineLimit(1)
                ShapeRows(state: state, layers: layers.reversed(), chosen: chosen) { chosen.formSymmetricDifference([$0]) }
                label(picked.count > 1 ? tr(R.combine_note, picked[0].shown) : tr(R.combine_two), 13, Am.OnDarkDim).lineSpacing(1.5).wide(.leading)
                HStack(spacing: 10) {
                    DialogPill(tr(R.cancel), primary: false, editor: true, action: close).frame(maxWidth: .infinity)
                    DialogPill(tr(R.combine_apply), enabled: picked.count > 1 && !busy, editor: true) { apply(picked) }.frame(maxWidth: .infinity)
                }
            }
            .padding(.top, 8).padding(.bottom, 16)
        }
    }

    private func way(_ kind: ShapeCombine) -> some View {
        let on = kind == how
        return Press(tr(kind.label), action: { how = kind }) {
            VStack(spacing: 6) {
                Icon(OutlineIcons.shared.All[Int(kind.ordinal)], 24, on ? Am.OnDark : Am.AccentGlow)
                label(tr(kind.label), 11, Am.OnDark).lineLimit(1).minimumScaleFactor(0.7)
            }
            .padding(.horizontal, 4).frame(maxWidth: .infinity).frame(height: 64).tileFace(on: on)
        }
        .accessibilityAddTraits(on ? .isSelected : [])
    }

    private func apply(_ picked: [Layer]) {
        busy = true
        Task {
            defer { busy = false }
            do {
                if let problem = try await state.combineShapes(ids: Set(picked.map { KotlinLong(value: $0.id) }), how: how) { toast(tr(problem.int32Value), long: true) } else { close() }
            } catch { toast(tr(R.combine_failed), long: true) }
        }
    }
}
