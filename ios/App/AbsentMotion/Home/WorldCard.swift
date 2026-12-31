import AmApp
import SwiftUI

struct WorldCard: View {
    var body: some View {
        Press(tr(R.world_new), scale: 0.98, action: { WorldDoor.shared.asked = true }) {
            HStack(spacing: 14) {
                Icon(HomeIcons.shared.Map, 26, Am.OnAccent).box(48).background(Am.Accent, in: Circle())
                VStack(alignment: .leading, spacing: 2) {
                    label(tr(R.world_new), 17, Am.Navy, .bold).lineLimit(2).minimumScaleFactor(0.8).multilineTextAlignment(.leading)
                    label("QHD · 2560 × 1440", 13, Am.HomeMid).lineLimit(1)
                }
                .wide(.leading)
                Icon(HomeIcons.shared.ChevronRight, 20, Am.HomeMid)
            }
            .padding(14).homeCard(24)
        }
    }
}
