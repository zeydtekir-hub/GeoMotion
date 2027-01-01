import AmApp
import SwiftUI

struct MapStyle: Identifiable, Hashable {
    let id: String
    let name: Int32

    static let known = [
        MapStyle(id: "satellite-v4", name: R.map_style_satellite), MapStyle(id: "hybrid-v4", name: R.map_style_hybrid), MapStyle(id: "streets-v4", name: R.map_style_streets),
        MapStyle(id: "outdoor-v4", name: R.map_style_outdoor), MapStyle(id: "dataviz-v4-dark", name: R.map_style_dark),
    ]
}

enum MapWay: Int, CaseIterable {
    case beat, tilted, still

    var name: Int32 {
        switch self {
        case .beat: R.map_move_beat
        case .tilted: R.map_3d
        case .still: R.map_move_none
        }
    }
}

struct MapScreen: View {
    let state: EditorState
    @Environment(\.editorScope) private var scope
    @AppStorage("map.style") private var style = MapStyle.known[0].id
    @AppStorage("map.own") private var own = ""
    @State private var key = MapKey.read()
    @State private var changing = false
    @State private var stage = MapStage()
    @State private var search = ""
    @State private var query = ""
    @State private var places: [MapPlace] = []
    @State private var picked: MapPlace?
    @AppStorage("map.way") private var way = MapWay.beat
    private var moves: Bool { way != .still }
    @AppStorage("map.bpm") private var bpm = Int(MapMove.shared.BPM)
    @State private var quality = MapQuality.quad
    @State private var progress: Double?
    @State private var work: Task<Void, Never>?
    @State private var notice: Int32?
    @State private var atlas: WorldAtlas?
    @State private var lands: [WorldCountry] = []
    @State private var ownFlags: [WorldKey: String] = [:]
    @State private var choosing = false
    @State private var flagFor: WorldCountry?

    var body: some View {
        ZStack {
            Am.TopBar.ignoresSafeArea()
            VStack(spacing: 0) {
                header
                if let key, !changing { chooser(MapService(key: key)) } else {
                    MapKeyPage(stored: key != nil, done: connect, removed: { MapKey.remove(); key = nil })
                }
            }
        }
        .modifier(SwipeBack(back: back))
        .layer(choosing) { MapLandsSheet(atlas: atlas, chosen: lands, flag: flag, toggle: toggle) { choosing = false } }
        .layer(flagFor) { country in
            FlagSheet(title: WorldHost.shared.name(country: country), chosen: flag(country), close: { flagFor = nil }, pick: { ownFlags[country.key] = $0; flagFor = nil }) {
                DialogPill(tr(R.flag_none), primary: false, editor: true) { ownFlags[country.key] = ""; flagFor = nil }.frame(maxWidth: .infinity)
            }
        }
        .task { if atlas == nil { atlas = try? await WorldHost.shared.atlas(year: 0) } }
        .onDisappear { work?.cancel() }
    }

    private var header: some View {
        HStack(spacing: 0) {
            BarButton(ChromeIcons.shared.Back, tr(R.topbar_back), height: 44, action: back)
            label(tr(R.map_title), 17, Am.OnDark, .bold).lineLimit(1).wide(.leading).padding(.leading, 6).accessibilityAddTraits(.isHeader)
            if key != nil && !changing && progress == nil {
                Press(tr(R.map_key_change), action: { changing = true }) { label(tr(R.map_key_change), 14, Am.OnDarkDim).lineLimit(1).padding(.horizontal, 12).frame(height: 44) }
            }
        }
        .frame(height: 52).padding(.horizontal, 8)
    }

    private func chooser(_ service: MapService) -> some View {
        VStack(spacing: 8) {
            HStack(spacing: 8) {
                SearchField($search, hint: tr(R.map_search)).frame(height: 38)
                if !moves { Press(tr(R.world_whole), enabled: progress == nil, scale: 0.96, action: { places = []; picked = nil; search = ""; notice = nil; stage.showWorld() }) {
                    label(tr(R.world_whole), 13, stage.whole ? Am.OnAccent : Am.OnDark, .bold).lineLimit(1).padding(.horizontal, 12).frame(height: 38).background(stage.whole ? Am.Accent : Am.Field, in: Capsule())
                }
                .accessibilityAddTraits(stage.whole ? .isSelected : []) }
            }
            ZStack(alignment: .top) {
                MapCanvas(stage: stage, service: service, map: style, lands: lands) { fault in Task { @MainActor in notice = fault.text } }
                    .overlay(alignment: .top) { MapCreditBar() }
                    .aspectRatio(CGFloat(shape.width) / CGFloat(max(shape.height, 1)), contentMode: .fit)
                    .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .allowsHitTesting(progress == nil)
                if !places.isEmpty { results }
            }
            MapLandsRow(chosen: lands, suggested: suggested, flag: flag, open: { Focus.drop(); choosing = true }, add: toggle, change: { flagFor = $0 }, remove: toggle)
                .disabled(progress != nil)
            chips(styles, active: { $0.id == style }, name: { tr($0.name) }) { style = $0.id; notice = nil }
            chips(MapWay.allCases, active: { $0 == way }, name: { tr($0.name) }) { chosen in
                way = chosen
                if moves { stage.leaveWorld() }
            }
            if moves { tempo } else { chips(MapQuality.allCases, active: { $0 == quality }, name: { tr($0.name) }) { quality = $0 } }
            if let notice { label(tr(notice), 13, Am.Accent).multilineTextAlignment(.center) }
            if let progress {
                AccentPill(tr(R.map_loading, Int(progress * 100)) + " · " + tr(R.cancel), primary: false, wide: true) { work?.cancel() }
            } else {
                AccentPill(tr(R.map_add), wide: true) { add(service) }
            }
            label(tr(R.map_terms), 11, Am.OnDarkDim).lineLimit(3).minimumScaleFactor(0.8).multilineTextAlignment(.center)
        }
        .padding(.horizontal, 12).padding(.bottom, 8)
        .debounce(search, into: $query)
        .task(id: query) { await find(service) }
    }

    @ViewBuilder private var tempo: some View {
        let source = MapHost.shared.tempo(state: state)
        if source != .counted {
            label(tr(source == .marks ? R.map_move_marks : R.map_move_music), 13, Am.OnDark).lineLimit(1).minimumScaleFactor(0.8).frame(height: 34)
        } else {
            HStack(spacing: 10) {
                label(tr(R.map_move_tempo, bpm), 13, Am.OnDark, .bold).lineLimit(1).fixedSize()
                ThinSlider(Float(bpm), range: Float(MapMove.shared.SLOWEST)...Float(MapMove.shared.FASTEST), enabled: progress == nil) { bpm = Int($0.rounded()) }
                    .accessibilityLabel(tr(R.map_move_tempo, bpm))
            }
            .frame(height: 34).padding(.horizontal, 4)
        }
        label(tr(source == .counted ? R.map_move_no_music : R.map_move_hint), 12, Am.OnDarkDim).lineLimit(2).minimumScaleFactor(0.8).multilineTextAlignment(.center)
    }

    private var suggested: WorldCountry? {
        guard let name = picked?.name, let atlas else { return nil }
        return atlas.countries.first { country in
            country.named && !lands.contains { $0.key == country.key } && country.ownNames.contains { $0.compare(name, options: [.caseInsensitive, .diacriticInsensitive]) == .orderedSame }
        }
    }

    private func flag(_ country: WorldCountry) -> String? {
        let key = ownFlags[country.key] ?? FlagHost.shared.key(country: country)
        return key?.isEmpty == true ? nil : key
    }

    private func toggle(_ country: WorldCountry) {
        notice = nil
        if lands.contains(where: { $0.key == country.key }) { lands.removeAll { $0.key == country.key }; return }
        lands.append(country)
        guard !stage.whole, let box = MapHost.shared.bounds(countries: lands)?.map(\.doubleValue) else { return }
        stage.show(MapPlace(id: "lands", name: "", west: box[0], south: box[1], east: box[2], north: box[3]))
    }

    private var shape: (width: Int, height: Int) {
        let scene = (width: Int(state.scene.width), height: Int(state.scene.height))
        return stage.whole ? MapPlan.worldShape(sceneWidth: scene.width, sceneHeight: scene.height) : scene
    }

    private var styles: [MapStyle] { MapStyle.known + (own.isEmpty ? [] : [MapStyle(id: own, name: R.map_style_own)]) }

    private var results: some View {
        VStack(spacing: 0) {
            ForEach(places) { place in
                Press(place.name, scale: 1, action: { go(place) }) { label(place.name, 14, Am.OnDark).lineLimit(1).wide(.leading).padding(.horizontal, 12).frame(height: 42) }
            }
        }
        .background(Am.Panel, in: RoundedRectangle(cornerRadius: 10, style: .continuous)).padding(6)
    }

    private func chips<Item: Hashable>(_ items: [Item], active: @escaping (Item) -> Bool, name: @escaping (Item) -> String, pick: @escaping (Item) -> Void) -> some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ForEach(items, id: \.self) { item in
                    let on = active(item)
                    Press(name(item), enabled: progress == nil, scale: 0.96, action: { pick(item) }) {
                        label(name(item), 13, on ? Am.OnAccent : Am.OnDark, on ? .bold : .regular).lineLimit(1).padding(.horizontal, 12).frame(height: 34).background(on ? Am.Accent : Am.Field, in: Capsule())
                    }
                    .accessibilityAddTraits(on ? .isSelected : [])
                }
            }
        }
        .frame(height: 34)
    }

    private func back() {
        if changing && key != nil { changing = false } else { work?.cancel(); state.mapOpen = false }
    }

    private func connect(_ link: MapLink, _ kept: Bool) {
        if let map = link.map {
            if !MapStyle.known.contains(where: { $0.id == map }) { own = map }
            style = map
        }
        notice = kept ? nil : R.map_key_not_kept
        key = link.key
        changing = false
    }

    private func find(_ service: MapService) async {
        let text = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard text.count > 2, text != picked?.name else { places = []; return }
        do {
            let found = try await service.places(text, language: Locale.current.language.languageCode?.identifier ?? "en")
            if !Task.isCancelled { places = found }
        } catch let fault as MapFault { notice = fault.text } catch {}
    }

    private func go(_ place: MapPlace) {
        picked = place
        places = []
        search = place.name
        notice = nil
        stage.show(place)
    }

    static func stages(of area: MapArea, sceneWidth: Int, sceneHeight: Int) -> [MapArea] {
        let wide = Double(MapMove.shared.wide(width: Int32(sceneWidth), height: Int32(sceneHeight))), near = Double(MapMove.shared.near(width: Int32(sceneWidth), height: Int32(sceneHeight)))
        let first = area.beginning(reach: wide)
        return [first.grown(wide), first.grown(near)]
    }

    static func flight(of area: MapArea) -> [MapArea] {
        let reaches = MapTilt.shared.REACHES.map { $0.doubleValue / Double(MapTilt.shared.start) }
        let first = area.beginning(reach: reaches[0])
        return reaches.map { first.grown($0) }
    }

    private func add(_ service: MapService) {
        guard let area = stage.area, let scope else { return }
        let sceneSize = (width: Int(state.scene.width), height: Int(state.scene.height)), map = style, tempo = Int32(bpm)
        let size = MapPlan.size(sceneWidth: shape.width, sceneHeight: shape.height, quality: moves ? .zoom : quality)
        let areas = switch way {
        case .beat: Self.stages(of: area, sceneWidth: sceneSize.width, sceneHeight: sceneSize.height)
        case .tilted: Self.flight(of: area)
        case .still: [area]
        }
        let plans = areas.map { MapPlan(area: $0, width: size.width, height: size.height) }
        let title = tr(R.map_title)
        let wish = atlas.flatMap { atlas in
            lands.isEmpty ? nil : MapLandWish(atlas: atlas, countries: lands, flags: lands.map { flag($0) ?? "" }, x: areas[0].x, y: areas[0].y, width: areas[0].width, height: areas[0].height)
        }
        progress = 0
        notice = nil
        work = Task { @MainActor in
            do {
                var pictures: [CGImage] = []
                for (i, plan) in plans.enumerated() {
                    pictures.append(try await service.picture(map: map, plan: plan) { value in
                        Task { @MainActor in if progress != nil { progress = (Double(i) + value) / Double(plans.count) } }
                    })
                }
                let files = try await Task.detached { [pictures] in try MapFiles.write(pictures, credit: MapCredit.picture(width: sceneSize.width, height: sceneSize.height)) }.value
                if Task.isCancelled { files.remove(); progress = nil; return }
                MapHost.shared.add(state: state, scope: scope, maps: files.maps.map(\.path), credit: files.credit.path, label: title, bpm: tempo, lands: wish) { added in
                    progress = nil
                    if added.boolValue { state.mapOpen = false } else { notice = R.map_err_add }
                }
            } catch {
                progress = nil
                if !(error is CancellationError) { notice = (error as? MapFault)?.text ?? R.map_err_add }
            }
        }
    }
}
