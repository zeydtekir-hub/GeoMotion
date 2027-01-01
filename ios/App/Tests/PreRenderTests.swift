@testable import AbsentMotion
import AmApp
import XCTest

@MainActor
final class PreRenderTests: XCTestCase {
    private var app: IosAppState { IosHost.shared.state! }

    private func box(_ id: Int, _ from: Int, _ until: Int, _ colour: String) -> String {
        "<shape id=\"\(id)\" label=\"Box \(id)\" startTime=\"\(from)\" endTime=\"\(until)\" fillType=\"color\" s=\".rect\"><transform><location value=\"540,960,0\"/></transform><fillColor value=\"\(colour)\"/><property name=\"size\" type=\"vec2\" value=\"300,300\"/></shape>"
    }

    private func wait(_ seconds: Int, until done: () -> Bool) async throws {
        for _ in 0..<(seconds * 20) where !done() { try await Task.sleep(for: .milliseconds(50)) }
    }

    func testOnlyTheChosenAreaIsRenderedAndRepeated() async throws {
        let cache = PreviewCache.shared, area = PreviewArea.shared
        let xml = "<scene width=\"1080\" height=\"1920\" fps=\"30\" totalTime=\"10000\" bgcolor=\"#ff101020\">" + box(1, 0, 10000, "#ffb794ff") + box(2, 2000, 4000, "#ffff9a3d") + box(3, 7000, 9000, "#ff20c0a0") + "</scene>"
        let id = app.store.create(scene: AmApp.Scene.companion.parse(xml: xml))
        defer { app.store.delete(id: id, aiDir: nil, keep: false) }
        try await app.open(id: id)
        let editor = try XCTUnwrap(app.editor), host = EditorHost(state: editor)
        editor.frame = 60
        editor.preRenderOpen = true
        try await photograph(world: "prerender-sheet")
        XCTAssertEqual(area.of(state: editor)?.first, 60)
        XCTAssertEqual(area.of(state: editor)?.last, 149)
        editor.preRenderOpen = false
        area.choose(state: editor, first: 60, last: 104)
        cache.render(state: editor, context: Desk.shared.context, scope: host.scope)
        func status() -> PreviewCache.PreRender { cache.preRender(state: editor, resources: (editor.engine.mediaRevision.value as? KotlinLong)?.int64Value ?? 0) }
        try await wait(60) { status() == .ready }
        XCTAssertEqual(status(), .ready)
        XCTAssertEqual(cache.first, 60)
        XCTAssertEqual(cache.last, 104)
        XCTAssertFalse(cache.covers(frame: 59))
        XCTAssertEqual(editor.frame, 60)
        try await photograph(world: "prerender-ready")

        editor.settings.countIn = 0
        editor.playing = true
        for _ in 0..<40 {
            try await Task.sleep(for: .milliseconds(100))
            XCTAssertTrue((60...104).contains(editor.frame), "\(editor.frame)")
        }
        XCTAssertTrue(editor.playing)
        editor.playing = false

        editor.edit(key: nil, pivot: nil) { $0.remove(id: 3) }
        try await Task.sleep(for: .seconds(1))
        XCTAssertEqual(status(), .ready)
        editor.edit(key: nil, pivot: nil) { $0.remove(id: 2) }
        try await Task.sleep(for: .seconds(1))
        XCTAssertEqual(status(), .outdated)
        cache.remove()
        area.clear()
        try await app.close()
    }
}
