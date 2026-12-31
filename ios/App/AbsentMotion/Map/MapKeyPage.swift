import AmApp
import SwiftUI

struct MapKeyPage: View {
    let stored: Bool
    let done: (MapLink, Bool) -> Void
    let removed: () -> Void
    @State private var text = ""
    @State private var fault: Int32?
    @State private var checking = false
    @Environment(\.openURL) private var openURL

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                label(tr(R.map_key_title), 20, Am.OnDark, .bold).accessibilityAddTraits(.isHeader)
                label(tr(R.map_key_body), 14, Am.OnDarkDim).lineSpacing(2)
                TextField("", text: $text, prompt: label(tr(R.map_key_hint), 14, Am.OnDarkDim)).font(UiType.font(14)).foregroundStyle(Am.OnDark).tint(Am.Accent)
                    .autocorrectionDisabled().textInputAutocapitalization(.never).keyboardType(.asciiCapable).submitLabel(.done).onSubmit(check)
                    .padding(.horizontal, 12).padding(.vertical, 12).background(Am.Field, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                if let fault { label(tr(fault), 13, Am.Accent) }
                AccentPill(tr(R.map_key_save), enabled: !checking && !text.isEmpty, wide: true, action: check)
                AccentPill(tr(R.map_key_get), primary: false, wide: true) { openLink("https://cloud.maptiler.com/account/keys/", openURL) }
                if stored { AccentPill(tr(R.map_key_remove), primary: false, wide: true, action: removed) }
                label(tr(R.map_terms), 12, Am.OnDarkDim).lineSpacing(2)
            }
            .padding(20).frame(maxWidth: 520).frame(maxWidth: .infinity)
        }
    }

    private func check() {
        guard !checking else { return }
        guard let link = MapLink(text) else { fault = R.map_key_unreadable; return }
        checking = true
        fault = nil
        Task { @MainActor in
            do {
                try await MapService(key: link.key).check(map: link.map ?? MapStyle.known[0].id)
                done(link, MapKey.save(link.key))
            } catch { fault = (error as? MapFault ?? .network).text }
            checking = false
        }
    }
}
