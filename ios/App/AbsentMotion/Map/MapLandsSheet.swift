import AmApp
import SwiftUI

struct MapLandsRow: View {
    let chosen: [WorldCountry]
    let suggested: WorldCountry?
    let flag: (WorldCountry) -> String?
    let open: () -> Void
    let add: (WorldCountry) -> Void
    let change: (WorldCountry) -> Void
    let remove: (WorldCountry) -> Void

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                plus(tr(R.map_lands_add), open)
                if let suggested { plus(WorldHost.shared.name(country: suggested)) { add(suggested) } }
                ForEach(chosen, id: \.key) { country in
                    let name = WorldHost.shared.name(country: country)
                    HStack(spacing: 0) {
                        Press(tr(R.flag_choose, name), scale: 0.94, action: { change(country) }) {
                            MapLandFlag(key: flag(country)).padding(.leading, 11).frame(height: 34).contentShape(Rectangle())
                        }
                        Press(name, scale: 0.96, action: { remove(country) }) {
                            HStack(spacing: 6) { label(name, 13, Am.OnDark, .bold).lineLimit(1); Icon(ChromeIcons.shared.Close, 12, Am.OnDarkDim) }
                                .padding(.leading, 8).padding(.trailing, 12).frame(height: 34).contentShape(Rectangle())
                        }
                    }
                    .overlay { Capsule().strokeBorder(Am.Accent, lineWidth: 1.5).allowsHitTesting(false) }
                }
            }
        }
        .frame(height: 34)
    }

    private func plus(_ name: String, _ action: @escaping () -> Void) -> some View {
        Press(name, scale: 0.96, action: action) {
            HStack(spacing: 6) { Icon(ChromeIcons.shared.Plus, 13, Am.OnDark); label(name, 13, Am.OnDark, .bold).lineLimit(1) }
                .padding(.horizontal, 12).frame(height: 34).background(Am.Field, in: Capsule())
        }
    }
}

struct MapLandFlag: View {
    let key: String?

    var body: some View {
        Group {
            if let key { FlagImage(key: key) } else { Icon(OutlineIcons.shared.Flag, 18, Am.OnDarkDim).fill().background(Am.Field).rounded(4) }
        }
        .frame(width: 29, height: 22)
    }
}

struct MapLandsSheet: View {
    private struct Entry: Identifiable {
        let country: WorldCountry
        let name: String
        var id: WorldKey { country.key }
    }

    let atlas: WorldAtlas?
    let chosen: [WorldCountry]
    let flag: (WorldCountry) -> String?
    let toggle: (WorldCountry) -> Void
    let close: () -> Void
    @State private var search = ""
    @State private var all: [Entry] = []

    private var found: [Entry] {
        let text = search.trimmingCharacters(in: .whitespaces)
        guard !text.isEmpty else { return all }
        let hits = all.filter { entry in entry.country.searchable.contains { $0.localizedStandardContains(text) } }
        func starts(_ entry: Entry) -> Bool { entry.name.range(of: text, options: [.caseInsensitive, .diacriticInsensitive, .anchored]) != nil }
        return hits.filter(starts) + hits.filter { !starts($0) }
    }

    var body: some View {
        MotionSheet(title: tr(R.map_lands_title), close: close) {
            VStack(spacing: 10) {
                label(tr(R.map_lands_hint), 13, Am.OnDarkDim).lineSpacing(1.5).wide(.leading)
                SearchField($search, hint: tr(R.world_search)).frame(height: 38)
                ScrollView {
                    LazyVStack(spacing: 0) { ForEach(found) { row($0) } }
                }
                .frame(height: 300)
                label(tr(R.world_source), 11, Am.OnDarkDim).lineLimit(3).minimumScaleFactor(0.8).multilineTextAlignment(.center)
                AccentPill(tr(R.done), wide: true, action: close)
            }
            .padding(.top, 8).padding(.bottom, 12)
        }
        .task(id: atlas == nil) {
            guard let atlas else { return }
            all = atlas.countries.filter { $0.named && $0.code != "AQ" }.map { Entry(country: $0, name: WorldHost.shared.name(country: $0)) }
                .sorted { $0.name.localizedStandardCompare($1.name) == .orderedAscending }
        }
    }

    private func row(_ entry: Entry) -> some View {
        let on = chosen.contains { $0.key == entry.id }
        return Press(entry.name, scale: 1, action: { toggle(entry.country) }) {
            HStack(spacing: 12) {
                MapLandFlag(key: flag(entry.country))
                label(entry.name, 15, Am.OnDark, on ? .bold : .regular).lineLimit(1).wide(.leading)
                if on { Icon(PanelIcons.shared.Check, 20, Am.Accent) }
            }
            .frame(height: 44).contentShape(Rectangle())
        }
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}
