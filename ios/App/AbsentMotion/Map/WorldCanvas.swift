import AmApp
import SwiftUI

struct WorldColours {
    let ocean: CGColor
    let land: CGColor
    let border: CGColor
    let picked: CGColor

    init(look: Int) {
        let c = WorldHost.shared.look(index: Int32(look)).map { UIColor(Color(argb: $0.int32Value)).cgColor }
        (ocean, land, border, picked) = (c[0], c[1], c[2], c[3])
    }
}

struct WorldCanvas: UIViewRepresentable {
    let shapes: WorldShapes
    let colours: WorldColours
    let picked: [Int]
    let traces: [CGPath]
    @Binding var part: WorldPart
    let tapped: (Int) -> Void

    func makeUIView(context: Context) -> WorldView { WorldView() }

    func updateUIView(_ view: WorldView, context: Context) {
        view.shapes = shapes
        view.colours = colours
        view.picked = picked
        view.traces = traces
        if !view.moving { view.part = part }
        view.changed = { part = $0 }
        view.tapped = tapped
        view.setNeedsDisplay()
    }
}

final class WorldView: UIView, UIGestureRecognizerDelegate {
    var shapes: WorldShapes?
    var colours: WorldColours?
    var picked: [Int] = []
    var traces: [CGPath] = []
    var part = WorldPart.whole
    var changed: (WorldPart) -> Void = { _ in }
    var tapped: (Int) -> Void = { _ in }
    private var touching = 0
    var moving: Bool { touching > 0 }

    init() {
        super.init(frame: .zero)
        contentMode = .redraw
        isOpaque = true
        let pan = UIPanGestureRecognizer(target: self, action: #selector(pan(_:))), pinch = UIPinchGestureRecognizer(target: self, action: #selector(pinch(_:)))
        for gesture in [pan, pinch] {
            gesture.delegate = self
            addGestureRecognizer(gesture)
        }
        addGestureRecognizer(UITapGestureRecognizer(target: self, action: #selector(tap(_:))))
    }

    @available(*, unavailable) required init?(coder: NSCoder) { nil }

    func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer) -> Bool { other.view === self }

    private var fit: CGAffineTransform {
        guard let shapes else { return .identity }
        let frame = WorldShapes.size, zoom = CGFloat(1 / part.size)
        let scale: CGFloat = shapes.scale(in: bounds.size) * zoom
        let x: CGFloat = (0.5 - CGFloat(part.left)) * zoom * bounds.width
        let y: CGFloat = (0.5 - CGFloat(part.top)) * zoom * bounds.height
        return CGAffineTransform(translationX: x, y: y).scaledBy(x: scale, y: scale).translatedBy(x: -frame.width / 2, y: -frame.height / 2)
    }

    private func track(_ gesture: UIGestureRecognizer) {
        switch gesture.state {
        case .began: touching += 1
        case .ended, .cancelled, .failed:
            touching = max(touching - 1, 0)
            if !moving { changed(part) }
        default: break
        }
        setNeedsDisplay()
    }

    @objc private func pan(_ gesture: UIPanGestureRecognizer) {
        let by = gesture.translation(in: self)
        gesture.setTranslation(.zero, in: self)
        if bounds.width > 0 { part = part.moved(x: by.x / bounds.width, y: by.y / bounds.height) }
        track(gesture)
    }

    @objc private func pinch(_ gesture: UIPinchGestureRecognizer) {
        let at = gesture.location(in: self)
        if bounds.width > 0 { part = part.zoomed(by: gesture.scale, x: at.x / bounds.width, y: at.y / bounds.height) }
        gesture.scale = 1
        track(gesture)
    }

    @objc private func tap(_ gesture: UITapGestureRecognizer) {
        let fit = fit
        guard let shapes, fit.a > 0 else { return }
        if let country = shapes.country(at: gesture.location(in: self).applying(fit.inverted()), reach: 14 / fit.a) { tapped(country) }
    }

    override func draw(_ rect: CGRect) {
        guard let context = UIGraphicsGetCurrentContext(), let shapes, let colours else { return }
        context.setFillColor(colours.ocean)
        context.fill(bounds)
        let fit = fit
        context.concatenate(fit)
        context.setLineJoin(.round)
        context.setLineWidth(0.6 / max(fit.a, 0.001))
        context.setStrokeColor(colours.border)
        func paint(_ path: CGPath, _ colour: CGColor, _ rule: CGPathFillRule = .evenOdd) {
            context.setFillColor(colour)
            context.addPath(path)
            context.fillPath(using: rule)
            context.addPath(path)
            context.strokePath()
        }
        paint(moving ? shapes.roughLand : shapes.land, colours.land, shapes.atlas.overlapping ? .winding : .evenOdd)
        let faded = colours.picked.copy(alpha: 0.4) ?? colours.picked
        for path in traces { paint(path, faded) }
        for index in picked where shapes.fine.indices.contains(index) { paint(moving ? shapes.coarse[index] : shapes.fine[index], colours.picked) }
    }
}
