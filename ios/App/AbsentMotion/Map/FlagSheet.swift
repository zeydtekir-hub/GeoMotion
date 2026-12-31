import AmApp
import PhotosUI
import SwiftUI

@MainActor
enum FlagPictures {
    private static let cache = NSCache<NSString, UIImage>()

    static func small(_ key: String) async -> UIImage? {
        if let ready = cache.object(forKey: key as NSString) { return ready }
        let url = Bundle.main.bundleURL.appending(path: "assets/geo/flags/\(key).png")
        guard let made = await UIImage(contentsOfFile: url.path)?.byPreparingThumbnail(ofSize: CGSize(width: 240, height: 180)) else { return nil }
        cache.setObject(made, forKey: key as NSString)
        return made
    }
}

struct FlagImage: View {
    let key: String
    @State private var picture: UIImage?

    var body: some View {
        Color.clear.background { if let picture { Image(uiImage: picture).resizable() } else { Am.Field } }
            .clipShape(RoundedRectangle(cornerRadius: 4, style: .continuous))
            .overlay { RoundedRectangle(cornerRadius: 4, style: .continuous).strokeBorder(Am.OnDark.opacity(0.15), lineWidth: 0.5) }
            .task(id: key) { picture = await FlagPictures.small(key) }
    }
}

struct FlagSheet<Extra: View>: View {
    let title: String
    let chosen: String?
    let close: () -> Void
    let pick: (String) -> Void
    @ViewBuilder let extra: () -> Extra
    @State private var search = ""
    @State private var flags: [WorldFlag] = []

    private var found: [WorldFlag] {
        let text = search.trimmingCharacters(in: .whitespaces)
        return text.isEmpty ? flags : flags.filter { flag in flag.searchable.contains { $0.localizedStandardContains(text) } }
    }

    var body: some View {
        MotionSheet(title: title, close: close) {
            VStack(spacing: 10) {
                SearchField($search, hint: tr(R.flag_search)).frame(height: 38)
                ScrollView {
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 84), spacing: 10)], spacing: 10) { ForEach(found, id: \.key) { cell($0) } }
                }
                .frame(height: 300)
                extra()
            }
            .padding(.top, 8).padding(.bottom, 16)
        }
        .task { flags = FlagHost.shared.all() }
    }

    private func cell(_ flag: WorldFlag) -> some View {
        let name = FlagHost.shared.name(flag: flag), on = flag.key == chosen
        return Press(name, scale: 0.96, action: { pick(flag.key) }) {
            VStack(spacing: 4) {
                FlagImage(key: flag.key).aspectRatio(4.0 / 3, contentMode: .fit).overlay { if on { RoundedRectangle(cornerRadius: 4, style: .continuous).strokeBorder(Am.Accent, lineWidth: 2.5) } }
                label(name, 11, on ? Am.OnDark : Am.OnDarkDim).lineLimit(2, reservesSpace: true).minimumScaleFactor(0.8).multilineTextAlignment(.center)
            }
        }
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

struct FlagLayerSheet: View {
    let state: EditorState
    let layer: Layer
    let close: () -> Void
    @State private var photo: PhotosPickerItem?
    @State private var choosing = false
    @State private var busy = false

    var body: some View {
        FlagSheet(title: tr(R.flag_title), chosen: nil, close: close, pick: { key in run { try await FlagHost.shared.set(state: state, layer: layer, key: key).boolValue } }) {
            label(tr(R.flag_note), 13, Am.OnDarkDim).lineSpacing(1.5).wide(.leading)
            HStack(spacing: 10) {
                if FlagHost.shared.has(state: state, layer: layer) {
                    DialogPill(tr(R.flag_none), primary: false, editor: true) { FlagHost.shared.remove(state: state, layer: layer); close() }.frame(maxWidth: .infinity)
                }
                DialogPill(tr(R.flag_own), enabled: !busy, editor: true) { choosing = true }.frame(maxWidth: .infinity)
            }
        }
        .disabled(busy)
        .photosPicker(isPresented: $choosing, selection: $photo, matching: .images)
        .onChange(of: photo) { _, item in if let item { own(item) } }
    }

    private func own(_ item: PhotosPickerItem) {
        photo = nil
        run {
            guard let data = try await item.loadTransferable(type: Data.self) else { return false }
            let kind = item.supportedContentTypes.first?.preferredFilenameExtension ?? "jpg"
            let file = FileManager.default.temporaryDirectory.appending(path: "flag-\(UUID().uuidString).\(kind)")
            try await Task.detached { try data.write(to: file) }.value
            return try await FlagHost.shared.setOwn(state: state, layer: layer, path: file.path).boolValue
        }
    }

    private func run(_ work: @escaping () async throws -> Bool) {
        guard !busy else { return }
        busy = true
        Task {
            let done = (try? await work()) ?? false
            busy = false
            if done { close() } else { toast(tr(R.flag_failed), long: true) }
        }
    }
}
