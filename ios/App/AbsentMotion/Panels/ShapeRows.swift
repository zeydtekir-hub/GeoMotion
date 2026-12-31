import AmApp
import SwiftUI

struct ShapeRows: View {
    let state: EditorState
    let layers: [Layer]
    let chosen: Set<Int64>
    let pick: (Int64) -> Void

    var body: some View {
        Hosted(make: { LayerPicturesHost(state: state) }, start: { $0.wanted = layers; $0.start() }, stop: { $0.stop() }) { pictures in
            ScrollView {
                VStack(spacing: 0) { ForEach(layers, id: \.id) { row($0, pictures) } }
            }
            .scrollBounceBehavior(.basedOnSize)
        }
        .frame(height: min(CGFloat(layers.count), 3.5) * 44).background(Am.Field).rounded(6)
    }

    private func row(_ layer: Layer, _ pictures: LayerPicturesHost) -> some View {
        let on = chosen.contains(layer.id)
        return Press(layer.shown, scale: 1, tint: Am.OnDark.opacity(0.1), action: { pick(layer.id) }) {
            HStack(spacing: 10) {
                LayerThumbnail(pictures: pictures, layer: layer).frame(width: 28, height: 28)
                label(layer.shown, 15, Am.OnDark).lineLimit(1).wide(.leading)
                if on { Icon(PanelIcons.shared.Check, 20, Am.AccentGlow) }
            }
            .padding(.horizontal, 12).frame(height: 44).background(on ? Am.AccentDeep.opacity(0.5) : .clear).contentShape(Rectangle())
        }
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}
