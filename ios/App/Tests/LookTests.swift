@testable import AbsentMotion
import AmApp
import SwiftUI
import XCTest

@MainActor
final class LookTests: XCTestCase {
    private var app: IosAppState { IosHost.shared.state! }

    private func photograph(_ name: String) async throws {
        try await Task.sleep(for: .seconds(2))
        guard let folder = ProcessInfo.processInfo.environment["LOOK_DIR"] else { return }
        let wish = URL(filePath: folder).appending(path: "\(name).wish")
        try Data().write(to: wish)
        for _ in 0..<300 where FileManager.default.fileExists(atPath: wish.path) { try await Task.sleep(for: .milliseconds(100)) }
    }

    func testEveryMainScreenShowsInLightAndDark() async throws {
        let settings = app.settings, theme = settings.theme, first = app.firstRun, news = app.whatsNew
        let folder = try XCTUnwrap(Bundle.main.resourceURL?.appending(path: "samples"))
        let xml = try String(contentsOf: folder.appending(path: "scenes/shapes.xml"), encoding: .utf8)
        let id = app.store.create(scene: AmApp.Scene.companion.parse(xml: xml))
        defer {
            app.store.delete(id: id, aiDir: nil, keep: false)
            settings.theme = theme
            app.firstRun = first
            app.whatsNew = news
        }
        app.whatsNew = nil
        Tutorial.shared.offerDismissed = true
        for (look, name) in [(Themes.shared.DEFAULT, "light"), ("Dark", "dark")] {
            settings.theme = look
            app.firstRun = first
            if first != nil { try await photograph("\(name)-first") }
            app.firstRun = nil
            try await photograph("\(name)-home")
            WorldDoor.shared.asked = true
            try await Task.sleep(for: .seconds(3))
            try await photograph("\(name)-world")
            WorldDoor.shared.closing += 1
            HomeChrome.shared.newAsked = true
            try await photograph("\(name)-new")
            try await app.open(id: id)
            let editor = try XCTUnwrap(app.editor)
            try await photograph("\(name)-editor")
            editor.addOpen = true
            try await photograph("\(name)-add")
            editor.addOpen = false
            editor.selectedId = KotlinLong(value: try XCTUnwrap(editor.scene.layers.first).id)
            try await photograph("\(name)-tools")
            try await app.close()
            XCTAssertNil(app.editor)
        }
    }

    func testTheMainColoursAreViolet() {
        for palette in [Palette.companion.AbsentMotion, Palette.companion.Dark, Palette.companion.Daylight] {
            for colour in [Color(palette.Accent), Color(palette.HomeAccent)] {
                var hue: CGFloat = 0, strength: CGFloat = 0
                UIColor(colour).getHue(&hue, saturation: &strength, brightness: nil, alpha: nil)
                XCTAssertTrue((0.68...0.80).contains(hue), "hue \(hue)")
                XCTAssertGreaterThan(strength, 0.3)
            }
        }
    }
}
