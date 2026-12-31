import SwiftUI

struct HomeGlow: View {
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let strength = scheme == .dark ? 0.34 : 0.24
        GeometryReader { space in
            let side = max(space.size.width, space.size.height)
            ZStack {
                spot(Am.HomeAccent, strength, side * 0.9).position(x: space.size.width * 0.95, y: space.size.height * 0.04)
                spot(Am.AccentLit, strength * 0.8, side * 0.75).position(x: 0, y: space.size.height * 0.42)
                spot(Am.HomeAccent, strength * 0.9, side * 0.85).position(x: space.size.width * 0.8, y: space.size.height)
            }
        }
        .ignoresSafeArea().allowsHitTesting(false).accessibilityHidden(true)
    }

    private func spot(_ colour: Color, _ strength: Double, _ size: CGFloat) -> some View {
        RadialGradient(colors: [colour.opacity(strength), colour.opacity(0)], center: .center, startRadius: 0, endRadius: size / 2).box(size)
    }
}
