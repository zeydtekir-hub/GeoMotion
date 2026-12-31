import AmApp
import SwiftUI

@Observable
final class WorldDoor {
    static let shared = WorldDoor()
    var asked = false
    var closing = 0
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
        WorldChooser(ratio: 16.0 / 9, action: tr(R.world_make), close: close) { atlas, wish in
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
        WorldChooser(ratio: CGFloat(state.scene.width) / CGFloat(max(state.scene.height, 1)), action: tr(R.world_add), close: { state.worldOpen = false }) { atlas, wish in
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
                ForEach(items, id: \.self) { item in
                    let on = item == active
                    Press(name(item), scale: 0.96, action: { pick(item) }) {
                        label(name(item), 13, on ? Am.OnAccent : Am.OnDark, on ? .bold : .regular).lineLimit(1).padding(.horizontal, 12).frame(height: 34).background(on ? Am.Accent : Am.Field, in: Capsule())
                    }
                    .accessibilityAddTraits(on ? .isSelected : [])
                }
            }
        }
        .frame(height: 34)
    }
}

struct WorldChooser<Extra: View, Below: View>: View {
    private static var projections: [Int32] { [R.world_robinson, R.world_equal, R.world_mercator] }
    private static var looks: [Int32] { [R.world_violet, R.world_night, R.world_light, R.world_nature] }

    let ratio: CGFloat
    let action: String
    let close: () -> Void
    let make: (WorldAtlas, WorldWish) async throws -> Bool
    @ViewBuilder let extra: () -> Extra
    @ViewBuilder let below: () -> Below
    @AppStorage("world.projection") private var projection = 0
    @AppStorage("world.look") private var look = 0
    @State private var atlas: WorldAtlas?
    @State private var shapes: WorldShapes?
    @State private var picked: [Int] = []
    @State private var part = WorldPart.whole
    @State private var search = ""
    @State private var morph = false
    @State private var busy = false
    @State private var failed = false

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
                ZStack(alignment: .top) {
                    map.aspectRatio(ratio, contentMode: .fit).clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous)).frame(maxWidth: .infinity, maxHeight: .infinity)
                    if !found.isEmpty { results }
                }
                if picked.isEmpty { label(tr(R.world_hint), 13, Am.OnDarkDim).multilineTextAlignment(.center).lineLimit(3).frame(minHeight: 34) } else { chosen }
                if picked.count == 2 { change }
                WorldChips(items: Array(Self.projections.indices), active: projection, name: { tr(Self.projections[$0]) }) { projection = $0 }
                WorldChips(items: Array(Self.looks.indices), active: look, name: { tr(Self.looks[$0]) }) { look = $0 }
                extra()
                if failed { label(tr(R.world_failed), 13, Am.Accent).multilineTextAlignment(.center) }
                AccentPill(action, enabled: shapes != nil && !busy, wide: true, action: run)
                below().disabled(busy)
                label(tr(R.world_source), 11, Am.OnDarkDim).lineLimit(3).minimumScaleFactor(0.8).multilineTextAlignment(.center)
            }
            .padding(.horizontal, 12).padding(.bottom, 8)
        }
        .modifier(SwipeBack(back: { if !busy { close() } }))
        .task(id: projection) { await load() }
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
            WorldCanvas(shapes: shapes, colours: WorldColours(look: look), picked: picked, part: $part) { toggle($0) }.allowsHitTesting(!busy).accessibilityLabel(tr(R.world_title))
        } else {
            Am.Field.overlay { ProgressView().tint(Am.Accent) }
        }
    }

    private var chosen: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ForEach(picked, id: \.self) { index in
                    Press(name(index), scale: 0.96, action: { toggle(index) }) {
                        HStack(spacing: 6) { label(name(index), 13, Am.OnDark, .bold).lineLimit(1); Icon(ChromeIcons.shared.Close, 12, Am.OnDarkDim) }
                            .padding(.horizontal, 12).frame(height: 34).overlay { Capsule().strokeBorder(Am.Accent, lineWidth: 1.5) }
                    }
                }
            }
        }
        .frame(height: 34)
    }

    private var change: some View {
        let text = tr(R.world_morph, name(picked[0]), name(picked[1]))
        return Press(text, enabled: !busy, scale: 0.97, action: { morph.toggle() }) {
            label(text, 13, morph ? Am.OnAccent : Am.OnDark, .bold).lineLimit(2).minimumScaleFactor(0.8).multilineTextAlignment(.center).padding(.horizontal, 12)
                .frame(maxWidth: .infinity, minHeight: 38).background(morph ? Am.Accent : Am.Field, in: Capsule())
        }
        .accessibilityAddTraits(morph ? .isSelected : [])
    }

    private var found: [WorldCountry] {
        let text = search.trimmingCharacters(in: .whitespaces)
        guard let atlas, !text.isEmpty else { return [] }
        let hits = atlas.countries.filter { country in country.searchable.contains { $0.localizedStandardContains(text) } }
        let first = hits.filter { country in country.searchable.contains { $0.range(of: text, options: [.caseInsensitive, .diacriticInsensitive, .anchored]) != nil } }
        return Array((first + hits.filter { hit in !first.contains { $0.index == hit.index } }).prefix(5))
    }

    private var results: some View {
        VStack(spacing: 0) {
            ForEach(found, id: \.index) { country in
                let title = WorldHost.shared.name(country: country)
                Press(title, scale: 1, action: { choose(Int(country.index)) }) { label(title, 14, Am.OnDark).lineLimit(1).wide(.leading).padding(.horizontal, 12).frame(height: 42) }
            }
        }
        .background(Am.Panel, in: RoundedRectangle(cornerRadius: 10, style: .continuous)).padding(6)
    }

    private func name(_ index: Int) -> String { atlas.map { WorldHost.shared.name(country: $0.countries[index]) } ?? "" }

    private func toggle(_ index: Int) {
        if picked.contains(index) { picked.removeAll { $0 == index } } else { picked.append(index) }
    }

    private func choose(_ index: Int) {
        search = ""
        Focus.drop()
        if !picked.contains(index) { picked.append(index) }
        if let box = shapes?.place(index, ratio: ratio) { part = .around(box) }
    }

    private func load() async {
        do {
            let read: WorldAtlas
            if let atlas { read = atlas } else { read = try await WorldHost.shared.atlas() }
            let wanted = projection
            let drawn = await Task.detached { WorldShapes(atlas: read, projection: wanted) }.value
            if Task.isCancelled { return }
            atlas = read
            shapes = drawn
        } catch { failed = !Task.isCancelled }
    }

    private func run() {
        guard let atlas, !busy else { return }
        busy = true
        failed = false
        let wish = WorldWish(projection: Int32(projection), look: Int32(look), picked: picked.map { KotlinInt(int: Int32($0)) }, left: part.left, top: part.top, part: part.size, morph: morph && picked.count == 2)
        Task {
            let done = (try? await make(atlas, wish)) ?? false
            busy = false
            if done { close() } else { failed = true }
        }
    }
}
