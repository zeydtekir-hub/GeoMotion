import AmApp
import SwiftUI

struct PointTools: View {
    let state: EditorState
    let mode: PointMode
    let contours: [Contour]
    let close: () -> Void

    var body: some View {
        let all = mode.holdsWholeContour(contours: contours)
        VStack(spacing: 4) {
            ToolHeader(title: tr(R.point_tools), value: tr(R.point_contour, "\(mode.contour + 1)"), back: close)
            row {
                tile(all ? ChromeIcons.shared.Close : ChromeIcons.shared.SelectAll, all ? R.point_select_none : R.point_select_all) { state.toggleContourPick(mode: mode) }
                tile(DrawingIcons.shared.RoundCorner, R.point_round) { state.openShaping(mode: mode, kind: .round, whole: !mode.multi || mode.pickCount(contours: contours) == 0) }
                tile(DrawingIcons.shared.VertexCurved, R.point_smooth) { state.smoothPoints(mode: mode) }
                tile(DrawingIcons.shared.VertexSharp, R.point_sharpen) { state.sharpenPoints(mode: mode) }
            }
            row {
                tile(DrawingIcons.shared.Simplify, R.point_simplify) { state.openShaping(mode: mode, kind: .simplify, whole: true) }
                tile(DrawingIcons.shared.MirrorAcross, R.point_flip_horizontal) { state.mirrorPoints(mode: mode, horizontal: true) }
                tile(DrawingIcons.shared.MirrorDown, R.point_flip_vertical) { state.mirrorPoints(mode: mode, horizontal: false) }
                tile(PanelIcons.shared.Reverse, R.point_reverse) { state.reverseContour(mode: mode) }
            }
        }
        .padding(.horizontal, 6).padding(.bottom, 6).fill().background(Am.PanelInset)
    }

    private func row<Tiles: View>(@ViewBuilder _ tiles: () -> Tiles) -> some View { HStack(spacing: 4) { tiles() }.tall() }

    private func tile(_ icon: ImageVector, _ name: Int32, action: @escaping () -> Void) -> some View {
        Press(tr(name), action: action) {
            VStack(spacing: 3) {
                Icon(icon, 22).frame(height: 24)
                label(tr(name), 10, Am.OnDark).lineLimit(2).multilineTextAlignment(.center).minimumScaleFactor(0.7).frame(height: 26)
            }
            .padding(.horizontal, 2).fill().background(Am.Button).rounded(5)
        }
    }
}

struct PointShapingBox: View {
    let state: EditorState
    let mode: PointMode
    let shaping: PointShaping
    let contour: Contour?

    var body: some View {
        let round = shaping.kind == .round, amount = state.shapingAmount(mode: mode)
        let name = tr(round ? R.point_round : R.point_simplify)
        let value = round ? tr(R.point_radius, fixed(shaping.plan.strength(amount: amount), 1)) : tr(R.point_count_of, "\(contour?.knots.count ?? 0)", "\(shaping.pointsBefore)")
        VStack(spacing: 10) {
            ToolHeader(title: name, value: shaping.usable ? value : "") { state.closeShaping(mode: mode) }
            if shaping.usable {
                ThinSlider(amount, tint: Am.Accent, done: { state.endShaping(mode: mode) }) { state.shapePoints(mode: mode, amount: $0) }
                    .accessibilityLabel(name).accessibilityValue(value).padding(.horizontal, 14)
            } else {
                label(tr(mode.multi && !shaping.whole && mode.pickCount(contours: state.pointContours(mode: mode)) == 0 ? R.point_multi_hint : round ? R.point_no_corners : R.point_too_few), 13, Am.Caption)
                    .multilineTextAlignment(.center).padding(.horizontal, 14).frame(minHeight: 32)
            }
            if round {
                Chips([mode.multi ? tr(R.point_scope_selection) : tr(R.a11y_point_number, "\(mode.point + 1)"), tr(R.point_scope_contour)], shaping.whole ? 1 : 0, home: false) { pick in
                    state.endShaping(mode: mode)
                    state.openShaping(mode: mode, kind: .round, whole: pick == 1)
                }
                .padding(.horizontal, 12)
            }
            Spacer(minLength: 0)
        }
        .fill().background(Am.PanelInset)
    }
}

private struct ToolHeader: View {
    let title: String
    let value: String
    let back: () -> Void

    var body: some View {
        HStack(spacing: 4) {
            BarButton(DrawingIcons.shared.Prev, tr(R.topbar_back), width: 36, height: 34, size: CGSize(width: 20, height: 20), action: back)
            label(title, 13, Am.OnDark, .medium).lineLimit(1).minimumScaleFactor(0.7).wide(.leading)
            label(value, 12, Am.Caption).monospacedDigit().lineLimit(1).minimumScaleFactor(0.7).padding(.trailing, 8)
        }
        .frame(height: 34)
    }
}
