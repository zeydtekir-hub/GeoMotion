import AmApp
import SwiftUI

enum WorldTelling: Int, CaseIterable {
    case together, grow, shape

    var name: Int32 {
        switch self {
        case .together: R.world_together
        case .grow: R.world_grow
        case .shape: R.world_shape
        }
    }
}

struct WorldTellingRow: View {
    let telling: WorldTelling
    let satellite: Bool
    let titled: Bool
    let grunge: Bool
    let tell: (WorldTelling) -> Void
    let turnSatellite: () -> Void
    let turnTitle: () -> Void
    let turnGrunge: () -> Void

    var body: some View {
        WorldChips(items: WorldTelling.allCases, active: telling, name: { tr($0.name) }, pick: tell)
        if telling == .grow {
            HStack(spacing: 6) {
                WorldChip(name: tr(R.world_satellite), on: satellite, pick: turnSatellite)
                WorldChip(name: tr(R.world_heading), on: titled, pick: turnTitle)
                WorldChip(name: tr(R.world_grunge), on: grunge, pick: turnGrunge)
                Spacer(minLength: 0)
            }
            label(tr(R.world_grow_hint), 12, Am.OnDarkDim).lineLimit(3).minimumScaleFactor(0.8).multilineTextAlignment(.center)
        }
    }
}

struct WorldKeyLayer: View {
    let close: () -> Void
    let connected: () -> Void

    var body: some View {
        ZStack {
            Am.TopBar.ignoresSafeArea()
            VStack(spacing: 0) {
                HStack(spacing: 0) {
                    BarButton(ChromeIcons.shared.Back, tr(R.topbar_back), height: 44, action: close)
                    label(tr(R.world_satellite), 17, Am.OnDark, .bold).lineLimit(1).wide(.leading).padding(.leading, 6).accessibilityAddTraits(.isHeader)
                }
                .frame(height: 52).padding(.horizontal, 8)
                MapKeyPage(stored: false, done: { _, _ in connected() }, removed: {})
            }
        }
        .modifier(SwipeBack(back: close))
    }
}

enum WorldJourney {
    private static let loading = 0.6

    @MainActor
    static func wish(stations: [WorldCountry], projection: Int, satellite: Bool, titled: Bool, grunge: Bool, width: Int, height: Int, progress: @escaping @MainActor (Double) -> Void) async throws -> (JourneyWish, MapFiles?) {
        guard let plan = try await JourneyHost.shared.plan(stations: stations, projection: Int32(projection), satellite: satellite, width: Int32(width), height: Int32(height), titled: titled) else { throw MapFault.network }
        var files: MapFiles?
        if satellite { files = try await maps(plan, width: width, height: height) { progress($0 * loading) } }
        let wish = JourneyWish(plan: plan, titled: titled, today: Int32(Calendar(identifier: .gregorian).component(.year, from: Date())), maps: files?.maps.map(\.path) ?? [], credit: files?.credit.path ?? "", grunge: grunge) { done in
            let share = done.doubleValue
            Task { @MainActor in progress(satellite ? loading + (1 - loading) * share : share) }
        }
        return (wish, files)
    }

    static func plans(_ areas: [[Double]], width: Int, height: Int) -> [MapPlan] {
        areas.enumerated().map { index, area in
            let size = MapPlan.size(sceneWidth: width, sceneHeight: height, quality: index == 0 ? .zoom : .quad)
            return MapPlan(area: MapArea(x: area[0], y: area[1], width: area[2], height: area[3]), width: size.width, height: size.height)
        }
    }

    @MainActor
    private static func maps(_ plan: JourneyPlan, width: Int, height: Int, progress: @escaping @MainActor (Double) -> Void) async throws -> MapFiles {
        guard let key = MapKey.read() else { throw MapFault.key }
        let service = MapService(key: key)
        let wanted = plans(JourneyHost.shared.areas(plan: plan).map { $0.map(\.doubleValue) }, width: width, height: height)
        var pictures: [CGImage] = []
        for (index, part) in wanted.enumerated() {
            pictures.append(try await service.picture(map: MapStyle.known[0].id, plan: part) { value in
                Task { @MainActor in progress((Double(index) + value) / Double(wanted.count)) }
            })
        }
        let files = try await Task.detached { [pictures] in try MapFiles.write(pictures, credit: MapCredit.picture(width: width, height: height)) }.value
        if Task.isCancelled { files.remove(); throw CancellationError() }
        return files
    }
}
