@testable import AbsentMotion
import AmApp
import XCTest

@MainActor
final class VectorTests: XCTestCase {
    private var app: IosAppState { IosHost.shared.state! }

    private let drawing = """
    <scene width="1080" height="1080" fps="60" totalTime="3000">\
    <shape id="1" label="Star" startTime="0" endTime="3000" s=".star" fillType="color"><transform><location value="380,540,0"/><scale value="2.6,2.6"/></transform><fillColor value="#ffb794ff"/></shape>\
    <shape id="2" label="Circle" startTime="0" endTime="3000" s=".circle" fillType="color"><transform><location value="640,540,0"/><scale value="2.2,2.2"/></transform><fillColor value="#ff7440e8"/></shape>\
    <shape id="3" label="Lines" startTime="0" endTime="3000" fillType="none"><path d="M200 900L880 900"/><path-stroke cap="round" join="round" line="dashed"><color value="#ffffffff"/><size value="12"/><dash value="50"/><gap value="30"/></path-stroke></shape>\
    </scene>
    """

    private func open() async throws -> (EditorState, String) {
        let id = app.store.create(scene: AmApp.Scene.companion.parse(xml: drawing))
        try await app.open(id: id)
        return (try XCTUnwrap(app.editor), id)
    }

    private func close(_ id: String) async throws {
        try await app.close()
        app.store.delete(id: id, aiDir: nil, keep: false)
    }

    func testShapesAreCombinedByTheEngine() async throws {
        let (editor, id) = try await open()
        try await photograph("vector-before")
        for how in ShapeCombine.entries {
            let problem = try await editor.combineShapes(ids: Set([1, 2].map { KotlinLong(value: $0) }), how: how)
            XCTAssertNil(problem, how.name)
            XCTAssertEqual(editor.scene.layers.count, 2, how.name)
            XCTAssertNotNil(editor.scene.layer(id: 1))
            try await photograph("vector-\(how.name.lowercased())")
            editor.undo()
            XCTAssertEqual(editor.scene.layers.count, 3, how.name)
        }
        try await close(id)
    }

    func testAShapeMorphsIntoAnother() async throws {
        let (editor, id) = try await open()
        let problem = try await editor.morphShape(id: 1, wish: MorphWish(target: 2, frames: 60, travels: true, hides: true))
        XCTAssertNil(problem)
        editor.frame = 30
        try await photograph("vector-morph")
        editor.undo()
        try await close(id)
    }

    func testThePointToolsFitTheScreen() async throws {
        let (editor, id) = try await open()
        editor.selectedId = KotlinLong(value: 1)
        editor.panel = .bordershadow
        try await photograph("vector-stroke")
        editor.panel = .tools
        editor.requestPoints(enter: true)
        let mode = try XCTUnwrap(editor.drawing as? PointMode)
        let before = editor.pointContours(mode: mode)[0].knots.count
        editor.openShaping(mode: mode, kind: .round, whole: true)
        editor.shapePoints(mode: mode, amount: 0.5)
        editor.endShaping(mode: mode)
        XCTAssertGreaterThan(editor.pointContours(mode: mode)[0].knots.count, before)
        try await photograph("vector-round")
        editor.leaveDrawing()
        try await close(id)
    }

    private func photograph(_ name: String) async throws {
        try await Task.sleep(for: .seconds(2))
        guard let folder = ProcessInfo.processInfo.environment["LOOK_DIR"] else { return }
        let wish = URL(filePath: folder).appending(path: "\(name).wish")
        try Data().write(to: wish)
        for _ in 0..<300 where FileManager.default.fileExists(atPath: wish.path) { try await Task.sleep(for: .milliseconds(100)) }
    }
}
