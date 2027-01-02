import AmApp
import SwiftUI

@Observable
final class WorldDoor {
    static let shared = WorldDoor()
    var asked = false
    var closing = 0
    var year: Int32 = 0
}

struct WorldSize: Hashable {
    let width: Int
    let height: Int

    static let offered = [WorldSize(width: 2560, height: 1440), WorldSize(width: 1920, height: 1080), WorldSize(width: 3840, height: 2160)]
    var name: String { (height == 1440 ? "QHD" : height == 1080 ? "Full HD" : "4K") + " · \(width) × \(height)" }
}

struct WorldHomeScreen: View {
    let app: IosAppState
    let close: () -> Void
    let made: (String) -> Void
    @State private var size = WorldSize.offered[0]
    @State private var opening = false

    var body: some View {
        WorldChooser(size: size, action: tr(R.world_make), close: close) { atlas, wish in
            guard let id = try await WorldHost.shared.create(app: app, atlas: atlas, wish: wish, width: Int32(size.width), height: Int32(size.height)) else { return false }
            await open(id)
            return true
        } extra: {
            WorldChips(items: WorldSize.offered, active: size, name: \.name) { size = $0 }
        } below: {
            Press(tr(R.world_tiles), action: tiles) { label(tr(R.world_tiles), 14, Am.OnDarkDim).lineLimit(1).frame(height: 36) }
        }
        .onChange(of: WorldDoor.shared.closing) { close() }
    }

    private func open(_ id: String) async {
        made(id)
        try? await app.open(id: id)
        close()
    }

    private func tiles() {
        guard !opening else { return }
        opening = true
        Task {
            defer { opening = false }
            guard let id = try? await WorldHost.shared.blank(app: app, width: Int32(size.width), height: Int32(size.height)) else { toast(tr(R.world_failed), long: true); return }
            await open(id)
            if app.editor?.projectId == id { app.editor?.mapOpen = true }
        }
    }
}

struct WorldEditorScreen: View {
    let state: EditorState

    var body: some View {
        WorldChooser(size: WorldSize(width: Int(state.scene.width), height: Int(state.scene.height)), action: tr(R.world_add), close: { state.worldOpen = false }) { atlas, wish in
            try await WorldHost.shared.add(state: state, atlas: atlas, wish: wish).boolValue
        } extra: { EmptyView() } below: { EmptyView() }
    }
}

struct WorldChips<Item: Hashable>: View {
    let items: [Item]
    let active: Item
    let name: (Item) -> String
    let pick: (Item) -> Void

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ForEach(items, id: \.self) { item in WorldChip(name: name(item), on: item == active) { pick(item) } }
            }
        }
        .frame(height: 34)
    }
}

struct WorldChip: View {
    let name: String
    let on: Bool
    let pick: () -> Void

    var body: some View {
        Press(name, scale: 0.96, action: pick) {
            label(name, 13, on ? Am.OnAccent : Am.OnDark, on ? .bold : .regular).lineLimit(1).padding(.horizontal, 12).frame(height: 34).background(on ? Am.Accent : Am.Field, in: Capsule())
        }
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

struct WorldYears: View {
    let years: [Int32]
    let active: Int32
    let pick: (Int32) -> Void

    var body: some View {
        ScrollViewReader { reader in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(years, id: \.self) { year in WorldChip(name: WorldHost.shared.yearName(year: year), on: year == active) { pick(year) }.id(year) }
                }
            }
            .onAppear { reader.scrollTo(active, anchor: .center) }
            .onChange(of: years) { reader.scrollTo(active, anchor: .center) }
            .onChange(of: active) { withAnimation { reader.scrollTo(active, anchor: .center) } }
        }
        .frame(height: 34).accessibilityElement(children: .contain).accessibilityLabel(tr(R.world_years))
    }
}

struct WorldChooser<Extra: View, Below: View>: View {
    private static var projections: [Int32] { [R.world_robinson, R.world_equal, R.world_mercator] }
    private static var looks: [Int32] { [R.world_violet, R.world_night, R.world_light, R.world_nature] }

    let size: WorldSize
    let action: String
    let close: () -> Void
    let make: (WorldAtlas, WorldWish) async throws -> Bool
    @ViewBuilder let extra: () -> Extra
    @ViewBuilder let below: () -> Below
    @AppStorage("world.projection") private var projection = 0
    @AppStorage("world.look") private var look = 0
    @State private var year = WorldDoor.shared.year
    @State private var years: [Int32] = [0]
    @State private var shapes: WorldShapes?
    @State private var picked: [WorldCountry] = []
    @State private var traces: [WorldKey: CGPath] = [:]
    @State private var part = WorldPart.whole
    @State private var search = ""
    @AppStorage("world.telling") private var telling = WorldTelling.grow
    @AppStorage("world.satellite") private var satellite = false
    @AppStorage("world.titled") private var titled = true
    @AppStorage("world.grunge") private var grunge = false
    @State private var connecting = false
    @State private var tellingHistory = false
    @State private var progress: Double?
    @State private var work: Task<Void, Never>?
    @State private var fault: Int32?
    @AppStorage("world.flags") private var flagged = true
    @State private var ownFlags: [WorldKey: String] = [:]
    @State private var flagFor: WorldCountry?
    @State private var busy = false

    private var ratio: CGFloat { CGFloat(size.width) / CGFloat(max(size.height, 1)) }
    private var grows: Bool { picked.count > 1 && telling == .grow }
    private var wanted: WorldWanted { WorldWanted(projection: projection, year: year) }
    private var ready: Bool { shapes?.wanted == wanted }

    var body: some View {
        ZStack {
            Am.TopBar.ignoresSafeArea()
            VStack(spacing: 8) {
                header
                HStack(spacing: 8) {
                    SearchField($search, hint: tr(R.world_search)).frame(height: 38)
                    Press(tr(R.world_whole), enabled: part != .whole, scale: 0.96, action: { part = .whole }) {
                        label(tr(R.world_whole), 13, Am.OnDark, .bold).lineLimit(1).padding(.horizontal, 12).frame(height: 38).background(Am.Field, in: Capsule())
                    }
                }
                Press(tr(R.world_history), enabled: !busy, scale: 0.97, action: { Focus.drop(); tellingHistory = true }) {
                    label(tr(R.world_history), 13, Am.OnDark, .bold).lineLimit(1).frame(maxWidth: .infinity, minHeight: 36).background(Am.Field, in: Capsule())
                }
                ZStack(alignment: .top) {
                    map.aspectRatio(ratio, contentMode: .fit).clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous)).frame(maxWidth: .infinity, maxHeight: .infinity)
                    if !found.isEmpty { results }
                }
                if years.count > 1 { WorldYears(years: years, active: year) { year = $0 }.disabled(busy) }
                if picked.isEmpty { label(tr(year == 0 ? R.world_hint : R.world_hint_history), 13, Am.OnDarkDim).multilineTextAlignment(.center).lineLimit(3).frame(minHeight: 34) } else { chosen }
                if !picked.isEmpty { waving }
                if picked.count > 1 {
                    WorldTellingRow(telling: telling, satellite: satellite, titled: titled, grunge: grunge, tell: { telling = $0; fault = nil }, turnSatellite: turnSatellite, turnTitle: { titled.toggle() }, turnGrunge: { grunge.toggle() }).disabled(busy)
                }
                if !grows || !satellite { styles.disabled(busy) }
                extra().disabled(busy)
                if let fault { label(tr(fault), 13, Am.Accent).multilineTextAlignment(.center) }
                if let progress {
                    AccentPill(tr(R.map_loading, Int(progress * 100)) + " · " + tr(R.cancel), primary: false, wide: true) { work?.cancel() }
                } else {
                    AccentPill(action, enabled: ready && !busy, wide: true, action: run)
                }
                below().disabled(busy)
                label(tr(year == 0 ? R.world_source : R.world_source_history), 11, Am.OnDarkDim).lineLimit(3).minimumScaleFactor(0.8).multilineTextAlignment(.center)
            }
            .padding(.horizontal, 12).padding(.bottom, 8)
        }
        .modifier(SwipeBack(back: { if !busy { close() } }))
        .layer(flagFor) { country in
            FlagSheet(title: WorldHost.shared.name(country: country), chosen: flag(country), close: { flagFor = nil }, pick: { choose(flag: $0, for: country) }) {
                DialogPill(tr(R.flag_none), primary: false, editor: true) { choose(flag: "", for: country) }.frame(maxWidth: .infinity)
            }
        }
        .layer(tellingHistory) { LandHistorySheet(close: { tellingHistory = false }, use: tell) }
        .layer(connecting) { WorldKeyLayer(close: { connecting = false }, connected: { connecting = false; satellite = true }) }
        .task { await loadYears() }
        .task(id: wanted) { await load() }
    }

    private var header: some View {
        HStack(spacing: 0) {
            BarButton(ChromeIcons.shared.Back, tr(R.topbar_back), height: 44, action: { if !busy { close() } })
            label(tr(R.world_title), 17, Am.OnDark, .bold).lineLimit(1).wide(.leading).padding(.leading, 6).accessibilityAddTraits(.isHeader)
        }
        .frame(height: 52).padding(.horizontal, -4)
    }

    @ViewBuilder private var map: some View {
        if let shapes {
            WorldCanvas(shapes: shapes, colours: WorldColours(look: look), picked: shown(shapes), traces: earlier(shapes), part: $part) { toggle(shapes.atlas.countries[$0]) }
                .allowsHitTesting(ready && !busy).accessibilityLabel(tr(R.world_title))
                .overlay { if !ready { ProgressView().tint(Am.Accent) } }
        } else {
            Am.Field.overlay { ProgressView().tint(Am.Accent) }
        }
    }

    private var styles: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ForEach(Self.projections.indices, id: \.self) { index in WorldChip(name: tr(Self.projections[index]), on: index == projection) { projection = index } }
                Am.OnDarkDim.opacity(0.4).frame(width: 1, height: 20).padding(.horizontal, 4)
                ForEach(Self.looks.indices, id: \.self) { index in WorldChip(name: tr(Self.looks[index]), on: index == look) { look = index } }
            }
        }
        .frame(height: 34)
    }

    private func shown(_ shapes: WorldShapes) -> [Int] { picked.filter { $0.year == shapes.wanted.year }.map { Int($0.index) } }

    private func earlier(_ shapes: WorldShapes) -> [CGPath] { picked.filter { $0.year != shapes.wanted.year }.compactMap { traces[$0.key] } }

    private var chosen: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ForEach(picked, id: \.key) { country in
                    let name = WorldHost.shared.name(country: country)
                    HStack(spacing: 0) {
                        if flagged {
                            Press(tr(R.flag_choose, name), enabled: !busy, scale: 0.94, action: { flagFor = country }) {
                                Group {
                                    if let key = flag(country) { FlagImage(key: key) } else { Icon(OutlineIcons.shared.Flag, 18, Am.OnDarkDim).fill().background(Am.Field).rounded(4) }
                                }
                                .frame(width: 29, height: 22).padding(.leading, 11).frame(height: 34).contentShape(Rectangle())
                            }
                        }
                        Press(name, enabled: !busy, scale: 0.96, action: { toggle(country) }) {
                            HStack(spacing: 6) { label(name, 13, Am.OnDark, .bold).lineLimit(1); Icon(ChromeIcons.shared.Close, 12, Am.OnDarkDim) }
                                .padding(.leading, flagged ? 8 : 12).padding(.trailing, 12).frame(height: 34).contentShape(Rectangle())
                        }
                    }
                    .overlay { Capsule().strokeBorder(Am.Accent, lineWidth: 1.5).allowsHitTesting(false) }
                }
            }
        }
        .frame(height: 34)
    }

    private var waving: some View {
        Press(tr(R.world_flags), enabled: !busy, scale: 0.97, action: { flagged.toggle() }) {
            label(tr(R.world_flags), 13, flagged ? Am.OnAccent : Am.OnDark, .bold).lineLimit(1).minimumScaleFactor(0.8).padding(.horizontal, 12)
                .frame(maxWidth: .infinity, minHeight: 36).background(flagged ? Am.Accent : Am.Field, in: Capsule())
        }
        .accessibilityAddTraits(flagged ? .isSelected : [])
    }

    private func flag(_ country: WorldCountry) -> String? {
        let key = ownFlags[country.key] ?? FlagHost.shared.key(country: country)
        return key?.isEmpty == true ? nil : key
    }

    private func choose(flag key: String, for country: WorldCountry) {
        ownFlags[country.key] = key
        flagFor = nil
    }

    private func turnSatellite() {
        fault = nil
        if satellite { satellite = false } else if MapKey.read() == nil { connecting = true } else { satellite = true }
    }

    private var found: [WorldCountry] {
        let text = search.trimmingCharacters(in: .whitespaces)
        guard ready, let atlas = shapes?.atlas, !text.isEmpty else { return [] }
        let hits = atlas.countries.filter { country in country.named && country.searchable.contains { $0.localizedStandardContains(text) } }
        func rank(_ country: WorldCountry) -> Int {
            func starts(_ name: String) -> Bool { name.range(of: text, options: [.caseInsensitive, .diacriticInsensitive, .anchored]) != nil }
            if country.ownNames.contains(where: starts) { return 0 }
            if country.ownNames.contains(where: { $0.localizedStandardContains(text) }) { return 1 }
            return country.searchable.contains(where: starts) ? 2 : 3
        }
        let ranked = hits.map { ($0, rank($0)) }
        return Array((0...3).flatMap { place in ranked.filter { $0.1 == place }.map(\.0) }.prefix(5))
    }

    private var results: some View {
        VStack(spacing: 0) {
            ForEach(found, id: \.index) { country in
                let title = WorldHost.shared.title(country: country)
                Press(title, scale: 1, action: { choose(country) }) { label(title, 14, Am.OnDark).lineLimit(1).wide(.leading).padding(.horizontal, 12).frame(height: 42) }
            }
        }
        .background(Am.Panel, in: RoundedRectangle(cornerRadius: 10, style: .continuous)).padding(6)
    }

    private func tell(_ stations: [WorldCountry]) {
        tellingHistory = false
        let wanted = wanted
        Task {
            traces = await Task.detached { Dictionary(stations.map { ($0.key, WorldShapes.trace($0, projection: wanted.projection)) }, uniquingKeysWith: { a, _ in a }) }.value
            picked = stations
            telling = .grow
            fault = nil
        }
    }

    private func toggle(_ country: WorldCountry) {
        if picked.contains(where: { $0.key == country.key }) { picked.removeAll { $0.key == country.key } } else { add(country) }
    }

    private func add(_ country: WorldCountry) {
        guard let shapes, ready, country.named, !picked.contains(where: { $0.key == country.key }) else { return }
        traces[country.key] = shapes.fine[Int(country.index)]
        picked.append(country)
    }

    private func choose(_ country: WorldCountry) {
        search = ""
        Focus.drop()
        add(country)
        if let box = shapes?.place(Int(country.index), ratio: ratio) { part = .around(box) }
    }

    private func loadYears() async {
        guard let found = try? await WorldHost.shared.years() else { return }
        years = [0] + found.map(\.int32Value).reversed()
    }

    private func load() async {
        let wanted = wanted
        WorldDoor.shared.year = wanted.year
        guard shapes?.wanted != wanted else { return }
        let last = shapes, kept = picked
        do {
            let read: WorldAtlas
            if let last, last.wanted.year == wanted.year { read = last.atlas } else { read = try await WorldHost.shared.atlas(year: wanted.year) }
            let (drawn, moved) = await Task.detached {
                (WorldShapes(atlas: read, projection: wanted.projection), Dictionary(uniqueKeysWithValues: kept.map { ($0.key, WorldShapes.trace($0, projection: wanted.projection)) }))
            }.value
            if Task.isCancelled { return }
            traces = moved
            shapes = drawn
            fault = nil
        } catch {
            if Task.isCancelled { return }
            fault = R.world_failed
            if let last { (projection, year) = (last.wanted.projection, last.wanted.year) }
        }
    }

    private func run() {
        guard let atlas = shapes?.atlas, ready, !busy else { return }
        let stations = picked, flags = flagged ? picked.map { flag($0) ?? "" } : [], morph = telling == .shape && picked.count > 1, journeying = grows
        busy = true
        fault = nil
        if journeying { progress = 0 }
        work = Task { @MainActor in
            var files: MapFiles?
            do {
                var journey: JourneyWish?
                if journeying {
                    let made = try await WorldJourney.wish(stations: stations, projection: projection, satellite: satellite, titled: titled, grunge: grunge, width: size.width, height: size.height) { if progress != nil { progress = $0 } }
                    journey = made.0
                    files = made.1
                }
                let wish = WorldWish(projection: Int32(projection), look: Int32(look), picked: stations, left: part.left, top: part.top, part: part.size, morph: morph, flags: flags, journey: journey)
                if try await make(atlas, wish) { close() } else { fault = R.world_failed }
            } catch {
                if !Task.isCancelled { fault = (error as? MapFault)?.text ?? R.world_failed }
            }
            files?.remove()
            progress = nil
            busy = false
        }
    }
}
