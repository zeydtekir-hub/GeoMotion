import AmApp
import MapKit
import SwiftUI

@Observable
final class MapStage {
    @ObservationIgnored fileprivate(set) weak var map: MKMapView?
    fileprivate(set) var whole = false

    var area: MapArea? {
        guard let map, map.bounds.width > 0 else { return nil }
        if whole { return .world(ratio: map.bounds.height / map.bounds.width) }
        let seen = map.visibleMapRect, world = MKMapSize.world
        return MapArea(x: seen.minX / world.width, y: seen.minY / world.height, width: seen.width / world.width, height: seen.height / world.height)
    }

    func showWorld() {
        whole = true
        DispatchQueue.main.async { [self] in
            guard whole, let map, let area else { return }
            map.layoutIfNeeded()
            let world = MKMapSize.world
            map.setVisibleMapRect(MKMapRect(x: 0, y: area.y * world.height, width: world.width, height: area.height * world.height), animated: false)
        }
    }

    func leaveWorld() { whole = false }

    func show(_ place: MapPlace) {
        whole = false
        DispatchQueue.main.async { [self] in center(place) }
    }

    private func center(_ place: MapPlace) {
        guard let map else { return }
        map.layoutIfNeeded()
        let corner = MKMapPoint(CLLocationCoordinate2D(latitude: place.north, longitude: place.west)), far = MKMapPoint(CLLocationCoordinate2D(latitude: place.south, longitude: place.east))
        let width = far.x >= corner.x ? far.x - corner.x : far.x - corner.x + MKMapSize.world.width
        map.setVisibleMapRect(MKMapRect(x: corner.x, y: corner.y, width: width, height: far.y - corner.y), animated: false)
    }
}

final class MapTilesOverlay: MKTileOverlay {
    let service: MapService
    let map: String
    let failed: @Sendable (MapFault) -> Void

    init(service: MapService, map: String, failed: @escaping @Sendable (MapFault) -> Void) {
        self.service = service
        self.map = map
        self.failed = failed
        super.init(urlTemplate: nil)
        canReplaceMapContent = true
        maximumZ = MapPlan.deepest
    }

    override func loadTile(at path: MKTileOverlayPath, result: @escaping (Data?, (any Error)?) -> Void) {
        Task.detached { [service, map, failed] in
            do {
                result(try await service.data(service.tile(map: map, zoom: path.z, column: path.x, row: path.y, small: true)), nil)
            } catch {
                if let fault = error as? MapFault { failed(fault) }
                result(nil, error)
            }
        }
    }
}

final class MapLandOverlay: MKMultiPolygon {
    let key: WorldKey

    init(_ country: WorldCountry) {
        key = country.key
        super.init(MapHost.shared.outline(country: country).map { ring in
            let corners = (0..<ring.size / 2).map { CLLocationCoordinate2D(latitude: Double(ring.get(index: $0 * 2 + 1)), longitude: Double(ring.get(index: $0 * 2))) }
            return MKPolygon(coordinates: corners, count: corners.count)
        })
    }
}

struct MapCanvas: UIViewRepresentable {
    let stage: MapStage
    let service: MapService
    let map: String
    let lands: [WorldCountry]
    let failed: @Sendable (MapFault) -> Void

    func makeCoordinator() -> Painter { Painter(stage: stage) }

    func makeUIView(context: Context) -> MKMapView {
        let view = MKMapView()
        view.delegate = context.coordinator
        view.preferredConfiguration = MKStandardMapConfiguration(elevationStyle: .flat)
        view.isRotateEnabled = false
        view.isPitchEnabled = false
        view.showsCompass = false
        view.showsScale = false
        view.setRegion(MKCoordinateRegion(center: CLLocationCoordinate2D(latitude: 47.5, longitude: 14), span: MKCoordinateSpan(latitudeDelta: 8, longitudeDelta: 8)), animated: false)
        stage.map = view
        return view
    }

    func updateUIView(_ view: MKMapView, context: Context) {
        let tiles = view.overlays.compactMap { $0 as? MapTilesOverlay }
        if tiles.first?.map != map || tiles.first?.service.key != service.key {
            view.removeOverlays(tiles)
            view.insertOverlay(MapTilesOverlay(service: service, map: map, failed: failed), at: 0, level: .aboveLabels)
        }
        let drawn = view.overlays.compactMap { $0 as? MapLandOverlay }, wanted = Set(lands.map(\.key))
        view.removeOverlays(drawn.filter { !wanted.contains($0.key) })
        for country in lands where !drawn.contains(where: { $0.key == country.key }) { view.addOverlay(MapLandOverlay(country), level: .aboveLabels) }
    }

    final class Painter: NSObject, MKMapViewDelegate {
        private let stage: MapStage

        init(stage: MapStage) { self.stage = stage }

        func mapView(_ mapView: MKMapView, regionWillChangeAnimated animated: Bool) {
            let touched = (mapView.subviews.first?.gestureRecognizers ?? []).contains { [.began, .changed, .ended].contains($0.state) }
            if touched && stage.whole { stage.whole = false }
        }

        func mapView(_ mapView: MKMapView, rendererFor overlay: any MKOverlay) -> MKOverlayRenderer {
            if let land = overlay as? MapLandOverlay {
                let painter = MKMultiPolygonRenderer(multiPolygon: land)
                painter.fillColor = UIColor(Am.Accent).withAlphaComponent(0.45)
                painter.strokeColor = .white
                painter.lineWidth = 1.5
                return painter
            }
            return (overlay as? MKTileOverlay).map(MKTileOverlayRenderer.init(tileOverlay:)) ?? MKOverlayRenderer(overlay: overlay)
        }
    }
}
