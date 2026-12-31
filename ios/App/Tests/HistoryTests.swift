@testable import AbsentMotion
import AmApp
import XCTest

@MainActor
final class HistoryTests: XCTestCase {
    private var app: IosAppState { IosHost.shared.state! }

    private func empire(_ year: Int32) async throws -> (WorldAtlas, WorldCountry) {
        let atlas = try await WorldHost.shared.atlas(year: year)
        return (atlas, try XCTUnwrap(atlas.countries.first { $0.ownNames.contains("Ottoman Empire") }, "\(year)"))
    }

    private func middle(_ path: CGPath) -> CGPoint? {
        let box = path.boundingBox
        for row in 1..<40 {
            for column in 1..<40 {
                let point = CGPoint(x: box.minX + box.width * CGFloat(column) / 40, y: box.minY + box.height * CGFloat(row) / 40)
                if path.contains(point, using: .evenOdd) { return point }
            }
        }
        return nil
    }

    func testEveryYearHasShapes() async throws {
        let years = try await WorldHost.shared.years().map(\.int32Value)
        XCTAssertGreaterThan(years.count, 50)
        XCTAssertEqual(years, years.sorted())
        XCTAssertFalse(years.contains(0))
        for year in years {
            let atlas = try await WorldHost.shared.atlas(year: year)
            XCTAssertEqual(atlas.year, year)
            XCTAssertTrue(atlas.overlapping)
            XCTAssertTrue(atlas.countries.contains { $0.named }, "\(year)")
            XCTAssertFalse(atlas.countries.contains { $0.rings.isEmpty }, "\(year)")
        }
    }

    func testTappingFindsAnEmpireButNoUnnamedLand() async throws {
        let (atlas, ottoman) = try await empire(1700)
        for projection in 0..<3 {
            let shapes = WorldShapes(atlas: atlas, projection: projection)
            let index = Int(ottoman.index)
            let point = try XCTUnwrap(middle(shapes.fine[index]))
            let hit = try XCTUnwrap(shapes.country(at: point, reach: 1))
            XCTAssertTrue(shapes.fine[hit].contains(point, using: .evenOdd))
            let ankara = CGPoint(x: shapes.fine[index].boundingBox.midX, y: shapes.fine[index].boundingBox.midY)
            for spot in [point, ankara] {
                if let found = shapes.country(at: spot, reach: 14) { XCTAssertTrue(atlas.countries[found].named) }
            }
            for land in atlas.countries where !land.named {
                let inside = try XCTUnwrap(middle(shapes.fine[Int(land.index)]))
                if let found = shapes.country(at: inside, reach: 14) { XCTAssertTrue(atlas.countries[found].named) }
            }
        }
    }

    func testAnEmpireChangesThroughTheYears() async throws {
        let (_, first) = try await empire(1500), (_, second) = try await empire(1700), (atlas, last) = try await empire(1914)
        let wish = WorldWish(projection: 0, look: 0, picked: [first, second, last], left: 0.42, top: 0.12, part: 0.3, morph: true, flags: [])
        let id = try await WorldHost.shared.create(app: app, atlas: atlas, wish: wish, width: 2560, height: 1440)
        let made = try XCTUnwrap(id)
        defer { app.store.delete(id: made, aiDir: nil, keep: false) }
        try await app.open(id: made)
        let editor = try XCTUnwrap(app.editor)
        XCTAssertEqual(editor.scene.layers.count, 3)
        let end = editor.scene.frameAt(timeMs: try XCTUnwrap(editor.scene.layers.last).endTime)
        for (name, frame) in [("history-start", 0), ("history-middle", end / 2), ("history-end", end - 1)] {
            editor.frame = frame
            try await photograph(world: name)
        }
        try await app.close()
    }

    func testTheChooserShowsAnEarlierYear() async throws {
        WorldDoor.shared.year = 1700
        defer { WorldDoor.shared.year = 0 }
        WorldDoor.shared.asked = true
        try await Task.sleep(for: .seconds(3))
        try await photograph(world: "history-chooser")
        WorldDoor.shared.closing += 1
    }
}
