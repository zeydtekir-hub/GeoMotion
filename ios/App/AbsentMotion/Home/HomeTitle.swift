import AmApp
import SwiftUI

struct HomeTitle: View {
    @State private var began: Date?

    var body: some View {
        HStack(spacing: 7) {
            Canvas { context, size in Self.mark(context, size, drawn: 1, dot: 1) }.box(24).opacity(began == nil ? 1 : 0).accessibilityHidden(true)
            label(TitleTrick.shared.WORD, 21, Am.Navy, .bold).lineLimit(1).minimumScaleFactor(0.6)
                .opacity(began == nil ? 1 : 0)
                .overlay {
                    if let began {
                        SwiftUI.TimelineView(.animation) { timeline in
                            Canvas { context, size in paint(context, size, Float(timeline.date.timeIntervalSince(began) * 1000)) }
                        }
                        .padding(.vertical, -8).allowsHitTesting(false)
                    }
                }
        }
        .contentShape(Rectangle()).onTapGesture(perform: start)
    }

    private func start() {
        guard began == nil else { return }
        began = Date()
        Task {
            try? await Task.sleep(for: .milliseconds(Int(TitleTrick.shared.LENGTH_MS)))
            began = nil
        }
    }

    private func paint(_ canvas: GraphicsContext, _ size: CGSize, _ ms: Float) {
        let trick = TitleTrick.shared
        let word = Array(trick.WORD), short = Array(trick.SHORT)
        let kept = trick.Kept.map(\.intValue)
        let all = CGSize(width: CGFloat.greatestFiniteMagnitude, height: .greatestFiniteMagnitude)
        func glyph(_ text: String) -> GraphicsContext.ResolvedText { canvas.resolve(label(text, 21, Am.Navy, .bold)) }
        func width(_ text: String) -> CGFloat { glyph(text).measure(in: all).width }
        let whole = width(trick.WORD)
        let fit = min(1, size.width / max(whole, 1))
        let gathered = CGFloat(trick.gathered(ms: ms)), folded = CGFloat(trick.folded(ms: ms)), leaving = CGFloat(trick.leaving(gathered: Float(gathered)))
        var context = canvas
        let grow = fit * (1 - 0.5 * folded)
        context.translateBy(x: size.width / 2, y: size.height / 2)
        context.scaleBy(x: grow, y: grow)
        let tight = short.map { width(String($0)) }
        let left = -tight.reduce(0, +) / 2
        func near(_ slot: Int) -> CGFloat { left + tight.prefix(slot).reduce(0, +) }
        if folded < 1 {
            for (i, letter) in word.enumerated() {
                let text = glyph(String(letter)), slot = kept.firstIndex(of: i), swaps = slot == 1
                let goal = slot.map(near) ?? near(i < kept[2] ? 2 : 3) - text.measure(in: all).width / 2
                let from = width(String(word[0..<i])) - whole / 2
                let at = CGPoint(x: from + (goal - from) * gathered, y: 0)
                var one = context
                one.opacity = Double((slot != nil && !swaps ? 1 : leaving) * (1 - folded))
                one.draw(text, at: at, anchor: .leading)
                if swaps {
                    one.opacity = Double(gathered * (1 - folded))
                    one.draw(glyph(String(short[1])), at: at, anchor: .leading)
                }
            }
        }
        logo(canvas, CGPoint(x: size.width / 2, y: size.height / 2), ms)
    }

    private func logo(_ canvas: GraphicsContext, _ center: CGPoint, _ ms: Float) {
        let trick = TitleTrick.shared, whole = CGFloat(trick.LOGO_DP)
        let drawn = CGFloat(trick.drawn(ms: ms))
        guard drawn > 0 else { return }
        var context = canvas
        context.translateBy(x: center.x - whole / 2, y: center.y - whole / 2)
        Self.mark(context, CGSize(width: whole, height: whole), drawn: drawn, dot: CGFloat(trick.dot(ms: ms)))
    }

    static func mark(_ canvas: GraphicsContext, _ size: CGSize, drawn: CGFloat, dot: CGFloat) {
        let unit = min(size.width, size.height) / 68
        func at(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: size.width / 2 + (x - 54) * unit, y: size.height / 2 + (y - 54) * unit) }
        let ink = GraphicsContext.Shading.linearGradient(Gradient(colors: [Am.HomeAccent, Am.AccentLit]), startPoint: at(32, 74), endPoint: at(76, 34))
        let curve = Path { $0.move(to: at(32, 74)); $0.addCurve(to: at(76, 34), control1: at(58, 74), control2: at(50, 34)) }
        canvas.stroke(curve.trimmedPath(from: 0, to: drawn), with: ink, style: StrokeStyle(lineWidth: 8 * unit, lineCap: .round))
        for center in [at(32, 74), at(76, 34)] {
            let r = 11 * unit * dot
            canvas.fill(Path { $0.addLines([CGPoint(x: center.x, y: center.y - r), CGPoint(x: center.x + r, y: center.y), CGPoint(x: center.x, y: center.y + r), CGPoint(x: center.x - r, y: center.y)]); $0.closeSubpath() }, with: ink)
        }
    }
}
