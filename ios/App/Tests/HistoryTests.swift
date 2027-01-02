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
        let wish = WorldWish(projection: 0, look: 0, picked: [first, second, last], left: 0.42, top: 0.12, part: 0.3, morph: true, flags: [], journey: nil)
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

    func testATerritoryGrowsThroughTheYears() async throws {
        let (_, first) = try await empire(1500), (_, second) = try await empire(1700), (atlas, last) = try await empire(1914)
        let stations = [first, second, last]
        var seen: [Double] = []
        let (journey, none) = try await WorldJourney.wish(stations: stations, projection: 0, satellite: false, titled: true, grunge: false, width: 1080, height: 1920) { seen.append($0) }
        XCTAssertNil(none)
        try await show(journey, stations: stations, atlas: atlas, name: "grow", layers: 7)
        XCTAssertEqual(try XCTUnwrap(seen.last), 1, accuracy: 0.001)
    }

    func testATerritoryGrowsOverMapPictures() async throws {
        let (_, first) = try await empire(1500), (_, second) = try await empire(1700), (atlas, last) = try await empire(1914)
        let stations = [first, second, last]
        let found = try await JourneyHost.shared.plan(stations: stations, projection: 0, satellite: true, width: 1080, height: 1920, titled: true)
        let plan = try XCTUnwrap(found), areas = JourneyHost.shared.areas(plan: plan).map { $0.map(\.doubleValue) }
        let pictures = try WorldJourney.plans(areas, width: 1080, height: 1920).map { wanted in
            XCTAssertLessThan(wanted.tiles.count, 60)
            XCTAssertTrue(wanted.tiles.contains { $0.frame.minX <= 0 && $0.frame.minY <= 0 })
            let format = UIGraphicsImageRendererFormat()
            format.scale = 1
            let image = UIGraphicsImageRenderer(size: CGSize(width: wanted.width, height: wanted.height), format: format).image { context in
                UIColor(red: 0.1, green: 0.2, blue: 0.3, alpha: 1).setFill()
                context.fill(CGRect(x: 0, y: 0, width: wanted.width, height: wanted.height))
            }
            return try XCTUnwrap(image.cgImage)
        }
        let files = try MapFiles.write(pictures, credit: MapCredit.picture(width: 1080, height: 1920))
        defer { files.remove() }
        let journey = JourneyWish(plan: plan, titled: true, today: 2027, maps: files.maps.map(\.path), credit: files.credit.path, grunge: true) { _ in }
        try await show(journey, stations: stations, atlas: atlas, name: "grow-map", layers: 8 + pictures.count)
    }

    private func show(_ journey: JourneyWish, stations: [WorldCountry], atlas: WorldAtlas, name: String, layers: Int) async throws {
        let flags = stations.map { FlagHost.shared.key(country: $0) ?? "" }
        let wish = WorldWish(projection: 0, look: 0, picked: stations, left: 0, top: 0, part: 1, morph: false, flags: flags, journey: journey)
        let id = try await WorldHost.shared.create(app: app, atlas: atlas, wish: wish, width: 1080, height: 1920)
        let made = try XCTUnwrap(id)
        defer { app.store.delete(id: made, aiDir: nil, keep: false) }
        try await app.open(id: made)
        let editor = try XCTUnwrap(app.editor)
        XCTAssertEqual(editor.scene.layers.count, layers)
        let fps = Double(editor.scene.fps)
        for (part, time) in [("start", 0.2), ("middle", 1.2), ("end", 1.7), ("last", 3.4)] {
            editor.frame = Int32(time * fps)
            try await photograph(world: "\(name)-\(part)")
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

extension HistoryTests {
    func testTheHistoryOfACountryEndsToday() async throws {
        let atlas = try await WorldHost.shared.atlas(year: 0)
        let turkey = try XCTUnwrap(atlas.countries.first { $0.code == "TR" })
        let steps = try await WorldHost.shared.history(today: turkey) { _ in }
        XCTAssertTrue(steps.contains { $0.country.name(language: "en") == "Ottoman Empire" })
        XCTAssertEqual(try XCTUnwrap(steps.last).country.year, 0)
    }
}
