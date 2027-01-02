@testable import AbsentMotion
import AmApp
import XCTest

@MainActor
final class WorldTests: XCTestCase {
    private var app: IosAppState { IosHost.shared.state! }

    func testTappingFindsTheCountryInEveryProjection() async throws {
        let atlas = try await WorldHost.shared.atlas(year: 0)
        for projection in 0..<3 {
            let shapes = WorldShapes(atlas: atlas, projection: projection)
            let outlines = WorldHost.shared.outlines(atlas: atlas, projection: Int32(projection), width: Int32(WorldShapes.size.width), height: Int32(WorldShapes.size.height), tolerance: 0.3)
            for code in ["AT", "TR", "BR", "AU"] {
                let country = try XCTUnwrap(atlas.countries.first { $0.code == code })
                let box = try XCTUnwrap(shapes.box(Int(country.index)))
                XCTAssertTrue(CGRect(origin: .zero, size: WorldShapes.size).contains(box))
                let mainland = try XCTUnwrap(outlines[Int(country.index)].max { $0.size < $1.size })
                let corners = (0..<mainland.size / 2).map { CGPoint(x: Double(mainland.get(index: $0 * 2)), y: Double(mainland.get(index: $0 * 2 + 1))) }
                let across = corners.map(\.x), down = corners.map(\.y)
                let middle = CGPoint(x: (across.min()! + across.max()!) / 2, y: (down.min()! + down.max()!) / 2)
                XCTAssertEqual(shapes.country(at: middle, reach: 1), Int(country.index), code)
            }
            XCTAssertNil(shapes.country(at: CGPoint(x: 5, y: 5), reach: 1))
        }
    }

    func testTheChosenWorldBecomesAQhdProject() async throws {
        let atlas = try await WorldHost.shared.atlas(year: 0)
        let picked = try ["AT", "TR"].map { code in try XCTUnwrap(atlas.countries.first { $0.code == code }) }
        let wish = WorldWish(projection: 0, look: 0, picked: picked, left: 0, top: 0, part: 1, morph: false, flags: [], journey: nil)
        let id = try await WorldHost.shared.create(app: app, atlas: atlas, wish: wish, width: 2560, height: 1440)
        let made = try XCTUnwrap(id)
        defer { app.store.delete(id: made, aiDir: nil, keep: false) }
        try await app.open(id: made)
        let editor = try XCTUnwrap(app.editor)
        XCTAssertEqual(editor.scene.width, 2560)
        XCTAssertEqual(editor.scene.height, 1440)
        XCTAssertEqual(editor.scene.layers.count, 4)
        try await photograph(world: "world-project")
        try await app.close()
    }

    func testOneTapTurnsTheWorldIntoA3dMap() async throws {
        let atlas = try await WorldHost.shared.atlas(year: 0)
        let picked = try ["AT", "TR"].map { code in try XCTUnwrap(atlas.countries.first { $0.code == code }) }
        let wish = WorldWish(projection: 0, look: 0, picked: picked, left: 0, top: 0, part: 1, morph: false, flags: [], journey: nil)
        let id = try await WorldHost.shared.create(app: app, atlas: atlas, wish: wish, width: 2560, height: 1440)
        let made = try XCTUnwrap(id)
        defer { app.store.delete(id: made, aiDir: nil, keep: false) }
        try await app.open(id: made)
        let editor = try XCTUnwrap(app.editor), screen = EditorHost(state: editor)
        editor.frame = 0
        let turkey = try XCTUnwrap(editor.scene.layers.last)
        editor.selectedId = KotlinLong(value: turkey.id)
        let host = LayerToolsHost(state: editor, scope: screen.scope, properties: {}, cameraMoves: {}, captions: {}, combine: {}, morph: {}, flag: {})
        let tile = try XCTUnwrap(host.more(layer: turkey).first { $0.tool.label == R.map_3d })
        tile.onClick()
        for _ in 0..<100 where editor.scene.layers.count < 6 { try await Task.sleep(for: .milliseconds(50)) }
        XCTAssertEqual(editor.scene.layers.count, 6)
        let camera = try XCTUnwrap(editor.selectedLayer)
        XCTAssertEqual(camera.kind, "camera")
        XCTAssertTrue(host.rows(layer: camera).flatMap { $0 }.contains { $0.tool.label == R.map_3d })
        try await photograph(world: "tilt-screen")
        for frame in [0, 36, 37, 74, 144] {
            editor.frame = Int32(frame)
            try await photograph(world: "tilt-\(frame)")
        }
        editor.undo()
        XCTAssertEqual(editor.scene.layers.count, 4)
        try await app.close()
    }

    func testTwoCountriesCanBecomeOneThatChanges() async throws {
        let atlas = try await WorldHost.shared.atlas(year: 0)
        let picked = try ["AT", "TR"].map { code in try XCTUnwrap(atlas.countries.first { $0.code == code }) }
        let wish = WorldWish(projection: 0, look: 0, picked: picked, left: 0.45, top: 0.15, part: 0.2, morph: true, flags: [], journey: nil)
        let id = try await WorldHost.shared.create(app: app, atlas: atlas, wish: wish, width: 2560, height: 1440)
        let made = try XCTUnwrap(id)
        defer { app.store.delete(id: made, aiDir: nil, keep: false) }
        try await app.open(id: made)
        let editor = try XCTUnwrap(app.editor)
        XCTAssertEqual(editor.scene.layers.count, 3)
        for (name, frame) in [("morph-start", 0), ("morph-middle", 60), ("morph-end", 110)] {
            editor.frame = Int32(frame)
            try await photograph(world: name)
        }
        try await app.close()
    }

    func testTheFlagTravelsWithTheChangingCountry() async throws {
        let atlas = try await WorldHost.shared.atlas(year: 1914), today = try await WorldHost.shared.atlas(year: 0)
        let ottoman = try XCTUnwrap(atlas.countries.first { $0.ownNames.contains("Ottoman Empire") }), turkey = try XCTUnwrap(today.countries.first { $0.code == "TR" })
        let flags = [ottoman, turkey].map { FlagHost.shared.key(country: $0) ?? "" }
        XCTAssertEqual(flags, ["ottoman", "tr"])
        let picked = [ottoman, try XCTUnwrap(today.countries.first { $0.code == "AT" })]
        let wish = WorldWish(projection: 0, look: 0, picked: picked, left: 0.45, top: 0.15, part: 0.25, morph: true, flags: ["ottoman", "at"], journey: nil)
        let id = try await WorldHost.shared.create(app: app, atlas: today, wish: wish, width: 2560, height: 1440)
        let made = try XCTUnwrap(id)
        defer { app.store.delete(id: made, aiDir: nil, keep: false) }
        try await app.open(id: made)
        let editor = try XCTUnwrap(app.editor)
        XCTAssertEqual(editor.scene.layers.count, 5)
        let country = try XCTUnwrap(editor.scene.layers.first { FlagHost.shared.has(state: editor, layer: $0) && $0.kind == "shape" && $0.fillType == "color" })
        for (name, frame) in [("flag-start", 0), ("flag-middle", 60), ("flag-end", 110)] {
            editor.frame = Int32(frame)
            try await photograph(world: name)
        }
        editor.frame = 0
        let changed = try await FlagHost.shared.set(state: editor, layer: country, key: "ussr")
        XCTAssertTrue(changed.boolValue)
        XCTAssertEqual(editor.scene.layers.count, 5)
        XCTAssertNotEqual(editor.selectedId?.int64Value, country.id)
        try await photograph(world: "flag-changed")
        try await app.close()
    }

    func testEveryFlagHasAPicture() async {
        for flag in FlagHost.shared.all() {
            let picture = await FlagPictures.small(flag.key)
            XCTAssertNotNil(picture, flag.key)
        }
    }

    func testThePreviewShowsWhatTheProjectGets() async throws {
        let atlas = try await WorldHost.shared.atlas(year: 0)
        let country = try XCTUnwrap(atlas.countries.first { $0.code == "TR" })
        for projection in 0..<3 {
            let shapes = WorldShapes(atlas: atlas, projection: projection)
            for (width, height) in [(1080, 1920), (1080, 1080), (2560, 1080), (2560, 1440)] {
                let rings = WorldHost.shared.outlines(atlas: atlas, projection: Int32(projection), width: Int32(width), height: Int32(height), tolerance: 0.3)[Int(country.index)]
                let xs = rings.flatMap { ring in (0..<ring.size / 2).map { Double(ring.get(index: $0 * 2)) / Double(width) } }
                let ys = rings.flatMap { ring in (0..<ring.size / 2).map { Double(ring.get(index: $0 * 2 + 1)) / Double(height) } }
                let place = try XCTUnwrap(shapes.place(Int(country.index), ratio: CGFloat(width) / CGFloat(height)))
                XCTAssertEqual(Double(place.minX), try XCTUnwrap(xs.min()), accuracy: 0.003)
                XCTAssertEqual(Double(place.maxX), try XCTUnwrap(xs.max()), accuracy: 0.003)
                XCTAssertEqual(Double(place.minY), try XCTUnwrap(ys.min()), accuracy: 0.003)
                XCTAssertEqual(Double(place.maxY), try XCTUnwrap(ys.max()), accuracy: 0.003)
            }
        }
    }

    func testThePartStaysInsideTheWorld() {
        XCTAssertEqual(WorldPart.whole.moved(x: 0.4, y: 0.4), .whole)
        let near = WorldPart.whole.zoomed(by: 4, x: 0.5, y: 0.5)
        XCTAssertEqual(near.size, 0.25, accuracy: 1e-9)
        XCTAssertEqual(near.left, 0.375, accuracy: 1e-9)
        XCTAssertEqual(near.moved(x: 10, y: -10), WorldPart(left: 0, top: 0.75, size: 0.25))
        XCTAssertEqual(near.zoomed(by: 0.01, x: 0, y: 0), .whole)
    }
}

@MainActor
func photograph(world name: String) async throws {
    try await Task.sleep(for: .seconds(4))
    guard let folder = ProcessInfo.processInfo.environment["LOOK_DIR"] else { return }
    let wish = URL(filePath: folder).appending(path: "\(name).wish")
    try Data().write(to: wish)
    for _ in 0..<300 where FileManager.default.fileExists(atPath: wish.path) { try await Task.sleep(for: .milliseconds(100)) }
}
