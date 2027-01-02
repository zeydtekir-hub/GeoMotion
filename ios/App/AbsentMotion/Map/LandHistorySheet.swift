import AmApp
import SwiftUI

struct LandHistorySheet: View {
    let close: () -> Void
    let use: ([WorldCountry]) -> Void
    @State private var search = ""
    @State private var countries: [WorldCountry] = []
    @State private var steps: [HistoryStep] = []
    @State private var ticked: Set<Int> = []
    @State private var reading: Double?
    @State private var work: Task<Void, Never>?
    @State private var failed = false

    private var found: [WorldCountry] {
        let text = search.trimmingCharacters(in: .whitespaces)
        guard !text.isEmpty else { return countries }
        return countries.filter { country in country.searchable.contains { $0.localizedStandardContains(text) } }
    }

    var body: some View {
        ZStack {
            Am.TopBar.ignoresSafeArea()
            VStack(spacing: 8) {
                HStack(spacing: 0) {
                    BarButton(ChromeIcons.shared.Back, tr(R.topbar_back), height: 44, action: { work?.cancel(); close() })
                    label(tr(R.world_history), 17, Am.OnDark, .bold).lineLimit(1).wide(.leading).padding(.leading, 6).accessibilityAddTraits(.isHeader)
                }
                .frame(height: 52).padding(.horizontal, -4)
                SearchField($search, hint: tr(R.world_history_search)).frame(height: 38)
                if failed { label(tr(R.world_failed), 13, Am.Accent) }
                if let reading {
                    label(tr(R.world_history_reading, Int(reading * 100)), 14, Am.OnDarkDim).frame(maxHeight: .infinity)
                } else if steps.isEmpty {
                    list
                } else {
                    years
                    AccentPill(tr(R.world_history_use, ticked.count), enabled: ticked.count > 1, wide: true) {
                        use(steps.indices.filter(ticked.contains).map { steps[$0].country })
                    }
                }
            }
            .padding(.horizontal, 12).padding(.bottom, 8)
        }
        .modifier(SwipeBack(back: { work?.cancel(); close() }))
        .task { await load() }
        .onChange(of: search) { if !search.isEmpty { work?.cancel(); steps = []; reading = nil } }
    }

    private var list: some View {
        ScrollView {
            LazyVStack(spacing: 4) {
                ForEach(found, id: \.index) { country in
                    let name = WorldHost.shared.name(country: country)
                    Press(name, scale: 0.98, action: { read(country) }) {
                        label(name, 14, Am.OnDark).lineLimit(1).wide(.leading).padding(.horizontal, 12).frame(height: 42).background(Am.Field, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                    }
                }
            }
        }
        .frame(maxHeight: .infinity)
    }

    private var years: some View {
        ScrollView {
            LazyVStack(spacing: 4) {
                ForEach(steps.indices, id: \.self) { index in
                    let country = steps[index].country
                    let title = WorldHost.shared.yearName(year: country.year) + ": " + WorldHost.shared.name(country: country)
                    let on = ticked.contains(index)
                    Press(title, scale: 0.98, action: { if on { ticked.remove(index) } else { ticked.insert(index) } }) {
                        HStack(spacing: 10) {
                            Image(systemName: on ? "checkmark.circle.fill" : "circle").foregroundStyle(on ? Am.Accent : Am.OnDarkDim)
                            label(title, 14, Am.OnDark).lineLimit(1).wide(.leading)
                        }
                        .padding(.horizontal, 12).frame(height: 42).background(Am.Field, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                    }
                    .accessibilityAddTraits(on ? .isSelected : [])
                }
            }
        }
        .frame(maxHeight: .infinity)
    }

    private func load() async {
        guard let atlas = try? await WorldHost.shared.atlas(year: 0) else { failed = true; return }
        countries = atlas.countries.filter(\.named).sorted { WorldHost.shared.name(country: $0).localizedStandardCompare(WorldHost.shared.name(country: $1)) == .orderedAscending }
    }

    private func read(_ country: WorldCountry) {
        search = ""
        Focus.drop()
        failed = false
        reading = 0
        work = Task { @MainActor in
            do {
                let found = try await WorldHost.shared.history(today: country) { done in
                    let share = done.doubleValue
                    Task { @MainActor in if reading != nil { reading = share } }
                }
                if Task.isCancelled { return }
                steps = found
                ticked = Set(found.indices.filter { found[$0].changed && (found[$0].country.year == 0 || found[$0].country.year >= -500) })
            } catch {
                if Task.isCancelled { return }
                failed = true
            }
            reading = nil
        }
    }
}
