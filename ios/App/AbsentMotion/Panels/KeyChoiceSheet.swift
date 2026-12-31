import AmApp
import SwiftUI

struct KeyChoiceSheet: View {
    let state: EditorState
    let close: () -> Void
    @Environment(\.wide) private var wide

    var body: some View {
        SheetStage(centred: wide, width: 560, close: close) {
            Hosted(make: { KeyChoice(state: state) }) { choice in
                VStack(alignment: .leading, spacing: 10) {
                    header(choice)
                    let rows = choice.rows
                    if rows.isEmpty {
                        label(tr(R.keys_empty), 14, Am.OnDarkDim).padding(.vertical, 20)
                    } else {
                        ScrollView { VStack(spacing: 8) { ForEach(rows.indices, id: \.self) { i in KeyLine(choice: choice, row: rows[i], title: title(rows[i], choice)) } } }.frame(height: min(CGFloat(rows.count) * 54, 270))
                        label(tr(R.keys_first_hint), 11, Am.OnDarkDim).fixedSize(horizontal: false, vertical: true)
                        paste(choice)
                        edit(choice)
                    }
                }
                .padding(.horizontal, 16).padding(.top, 6).padding(.bottom, 4)
            }
        }
    }

    private func title(_ row: KeyRow, _ choice: KeyChoice) -> String {
        let name = choice.effectLabel(row: row) ?? refLabel(row.ref)
        guard Set(choice.rows.map(\.layer)).count > 1, let layer = state.scene.layer(id: row.layer) else { return name }
        return "\(layer.shown) · \(name)"
    }

    private func header(_ choice: KeyChoice) -> some View {
        HStack(spacing: 8) {
            VStack(alignment: .leading, spacing: 2) {
                label(tr(R.keys_title), 17, Am.OnDark, .bold).lineLimit(1).accessibilityAddTraits(.isHeader)
                label(tr(R.keys_chosen, choice.count), 13, Am.OnDarkDim).lineLimit(1)
            }
            Spacer(minLength: 0)
            RampChip(text: tr(choice.allPicked ? R.keys_none : R.keys_all), active: false) { choice.toggleAll() }.frame(height: 34)
        }
    }

    @ViewBuilder private func paste(_ choice: KeyChoice) -> some View {
        if let curve = state.copiedCurve {
            HStack(spacing: 6) {
                Drawing { $0.drawCurveThumbOf(easing: curve, tint: Am.Accent.argb) }.frame(width: 30, height: 30)
                button(R.keys_paste, choice.canPaste(how: .same), accent: true) { applied(choice.paste(how: .same)) }
                button(R.keys_reversed, choice.canPaste(how: .reversed)) { applied(choice.paste(how: .reversed)) }
                button(R.keys_mirrored, choice.canPaste(how: .mirrored)) { applied(choice.paste(how: .mirrored)) }
            }
        } else {
            label(tr(R.keys_no_curve), 13, Am.OnDarkDim)
        }
    }

    private func edit(_ choice: KeyChoice) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            button(R.keys_turn, choice.canMoveKeys) { choice.reverse() }
            label(tr(R.keys_stretch), 12, Am.OnDarkDim).lineLimit(1)
            HStack(spacing: 6) {
                ForEach([50, 80, 125, 150, 200] as [Int32], id: \.self) { percent in
                    button("\(percent) %", choice.canMoveKeys) { choice.stretch(percent: percent) }
                }
            }
        }
    }

    private func applied(_ count: Int32) { toast(tr(R.keys_applied, count)) }

    private func button(_ text: Int32, _ enabled: Bool, accent: Bool = false, action: @escaping () -> Void) -> some View { button(tr(text), enabled, accent: accent, action: action) }

    private func button(_ text: String, _ enabled: Bool, accent: Bool = false, action: @escaping () -> Void) -> some View {
        Press(text, enabled: enabled, scale: 1, dim: 0.4, action: action) {
            label(text, 13, accent ? Am.OnAccent : Am.OnDark).lineLimit(1).minimumScaleFactor(0.7).padding(.horizontal, 6).frame(maxWidth: .infinity, minHeight: 38)
                .background(accent ? Am.Accent : Am.Button, in: RoundedRectangle(cornerRadius: 6, style: .continuous))
        }
    }
}

private struct KeyLine: View {
    let choice: KeyChoice
    let row: KeyRow
    let title: String
    private let margin: CGFloat = 14

    var body: some View {
        let picks = row.picks
        VStack(alignment: .leading, spacing: 2) {
            Press(title, scale: 1, action: { choice.toggleRow(row: row) }) { label(title, 12, Am.OnDark).lineLimit(1).wide(.leading).contentShape(Rectangle()) }
            GeometryReader { space in
                let places = row.times.map { margin + (space.size.width - 2 * margin) * CGFloat(min(max($0.floatValue, 0), 1)) }
                ZStack {
                    Capsule().fill(Am.Well).frame(height: 3).padding(.horizontal, margin)
                    ForEach(picks.indices, id: \.self) { i in
                        let on = choice.picked(pick: picks[i])
                        Rectangle().fill(on ? Am.Accent : Am.OnDarkDim).frame(width: 13, height: 13).rotationEffect(.degrees(45)).position(x: places[i], y: space.size.height / 2)
                            .accessibilityElement().accessibilityLabel("\(title) \(i + 1)").accessibilityAddTraits(on ? [.isButton, .isSelected] : .isButton)
                            .accessibilityAction { choice.toggle(pick: picks[i]) }
                    }
                }
                .contentShape(Rectangle())
                .onTapGesture { spot in
                    if let near = places.indices.min(by: { abs(places[$0] - spot.x) < abs(places[$1] - spot.x) }) { choice.toggle(pick: picks[near]) }
                }
            }
            .frame(height: 30).background(Am.Field, in: RoundedRectangle(cornerRadius: 6, style: .continuous))
        }
        .frame(height: 46)
    }
}
