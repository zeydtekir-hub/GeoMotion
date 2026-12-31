import AmApp
import SwiftUI

struct HomeBar: View {
    let page: Int
    let wide: Bool
    let classic: Bool
    let new: () -> Void
    let go: (Int) -> Void
    @State private var held = false
    @State private var width: CGFloat = 1
    @Environment(\.layoutDirection) private var direction
    private var gap: CGFloat { classic ? 64 : 0 }
    private var side: CGFloat { width * 0.2 }

    var body: some View {
        if classic {
            ZStack(alignment: .top) {
                tabs.frame(maxWidth: wide ? 600 : .infinity).padding(.top, 6).frame(maxWidth: .infinity)
                    .background { Rectangle().fill(Am.Card).shadow(color: .black.opacity(0.22), radius: 7, y: 1).ignoresSafeArea() }
                    .padding(.top, 16)
                Press(tr(R.home_new_project), scale: 0.9, action: new) {
                    Icon(HomeIcons.shared.Plus, 24, Am.OnAccent).box(56).background(Am.Accent, in: Circle()).shadow(color: Am.Accent.opacity(0.45), radius: 9, y: 4)
                }
            }
        } else {
            HStack(spacing: 10) {
                tabs.glass(Capsule())
                Press(tr(R.home_new_project), scale: 0.9, action: new) { Icon(HomeIcons.shared.Plus, 26, Am.OnAccent).box(62).glass(Circle(), tint: Am.Accent, interactive: true) }
            }
            .frame(maxWidth: wide ? 600 : 460).padding(.horizontal, 14).padding(.bottom, 4)
        }
    }

    private var tabs: some View {
        HStack(spacing: 0) {
            item(0, R.home_tab_projects, HomeIcons.shared.ProjectsTab, HomeIcons.shared.ProjectsTabOff)
            item(3, R.home_tab_community, HomeIcons.shared.CommunityTabOn, HomeIcons.shared.CommunityTab)
            if classic { Color.clear.frame(width: gap) }
            item(1, R.home_tab_templates, HomeIcons.shared.TemplatesTabOn, HomeIcons.shared.TemplatesTab)
            item(2, R.home_tab_tools, HomeIcons.shared.ToolsTabOn, HomeIcons.shared.ToolsTab)
        }
        .frame(maxWidth: .infinity).frame(height: 62).onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        .contentShape(Rectangle()).simultaneousGesture(slide).animation(.enter, value: page)
    }

    private func item(_ i: Int, _ name: Int32, _ filled: ImageVector, _ hollow: ImageVector) -> some View {
        Press(scale: 0.92, action: { if page != i { Haptic.tick() }; go(i) }) {
            let on = page == i
            if classic {
                VStack(spacing: 3) {
                    Icon(on ? filled : hollow, 24, on ? Am.HomeAccent : Am.HomeMid)
                    label(tr(name), 12, on ? Am.HomeAccent : Am.HomeMid, .medium).lineLimit(1).minimumScaleFactor(0.75)
                }
                .padding(.horizontal, 2).fill()
            } else {
                HStack(spacing: 6) {
                    Icon(on ? filled : hollow, 24, on ? Am.HomeAccent : Am.HomeMid)
                    if on { label(tr(name), 13, Am.HomeAccent, .bold).lineLimit(1).minimumScaleFactor(0.6).transition(.opacity) }
                }
                .padding(.horizontal, 8).fill()
                .background { Capsule().fill(Am.HomeAccent.opacity(on ? held ? 0.3 : 0.18 : 0)).padding(5) }
            }
        }
        .frame(width: classic ? nil : page == i ? max(width - 3 * side, 0) : side)
        .accessibilityLabel(tr(name)).accessibilityAddTraits(page == i ? .isSelected : [])
    }

    private var slide: some Gesture {
        LongPressGesture(minimumDuration: 0.4).sequenced(before: DragGesture(minimumDistance: 0)).onChanged { value in
            guard case .second(true, let drag) = value else { return }
            if !held { held = true; Haptic.hold() }
            guard let x = drag?.location.x, let next = under(x), next != page else { return }
            Haptic.tick()
            go(next)
        }
        .onEnded { _ in held = false }
    }

    private func under(_ x: CGFloat) -> Int? {
        let right = direction == .rightToLeft
        if classic { return BarSlide.shared.tab(x: Float(x), width: Float(width), gap: Float(gap), tools: true, rtl: right)?.intValue }
        var left = min(max(right ? width - x : x, 0), width)
        for i in [0, 3, 1, 2] {
            let own = page == i ? width - 3 * side : side
            if left < own { return i }
            left -= own
        }
        return 2
    }
}
