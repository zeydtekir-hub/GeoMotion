import AmApp
import SwiftUI

struct NewProjectHero: View {
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 30, style: .continuous)
        Press(tr(R.home_new_project), scale: 0.98, action: action) {
            ZStack(alignment: .leading) {
                LinearGradient(colors: [Color(argb: Int32(bitPattern: 0xFF4A1FB8)), Color(argb: Int32(bitPattern: 0xFF7440E8)), Color(argb: Int32(bitPattern: 0xFFB04BE0))], startPoint: .bottomLeading, endPoint: .topTrailing)
                Canvas { context, size in paint(context, size) }.accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 12) {
                    label(tr(R.home_new_project), 24, .white, .bold).lineLimit(2).minimumScaleFactor(0.7).multilineTextAlignment(.leading)
                    Icon(HomeIcons.shared.Plus, 22, Color(argb: Int32(bitPattern: 0xFF4A1FB8))).box(42).background(.white, in: Circle())
                }
                .frame(maxWidth: 190, alignment: .leading).padding(.leading, 22)
            }
            .frame(height: 142).clipShape(shape).overlay { shape.strokeBorder(.white.opacity(0.22), lineWidth: 1) }
        }
    }

    private func paint(_ context: GraphicsContext, _ size: CGSize) {
        let from = CGPoint(x: size.width * 0.52, y: size.height * 0.8), to = CGPoint(x: size.width * 0.9, y: size.height * 0.24)
        let middle = (from.x + to.x) / 2
        for step in 0..<4 {
            let shift = CGFloat(step) * 13
            let curve = Path { $0.move(to: CGPoint(x: from.x, y: from.y + shift)); $0.addCurve(to: CGPoint(x: to.x, y: to.y + shift), control1: CGPoint(x: middle, y: from.y + shift), control2: CGPoint(x: middle, y: to.y + shift)) }
            context.stroke(curve, with: .color(.white.opacity(step == 0 ? 0.95 : 0.24 - Double(step) * 0.06)), style: StrokeStyle(lineWidth: step == 0 ? 5 : 3, lineCap: .round))
        }
        for center in [from, to] {
            context.fill(Path { $0.addLines([CGPoint(x: center.x, y: center.y - 11), CGPoint(x: center.x + 11, y: center.y), CGPoint(x: center.x, y: center.y + 11), CGPoint(x: center.x - 11, y: center.y)]); $0.closeSubpath() }, with: .color(.white))
        }
    }
}
