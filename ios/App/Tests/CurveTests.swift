import AmApp
import XCTest
@testable import AbsentMotion

final class CurveTests: XCTestCase {
    func testTheAppCarriesItsOwnName() {
        XCTAssertEqual(Bundle.main.object(forInfoDictionaryKey: "CFBundleDisplayName") as? String, BuildConfig.shared.APP_NAME)
        XCTAssertFalse(Bundle.main.bundleIdentifier?.contains("absentmotion") ?? true)
    }

    func testACurveTravelsAsText() {
        let curve = CurveText.shared.read(text: "cubic-bezier(0.8, 0, 0.1, 1)")
        XCTAssertEqual(curve?.type, "cubicBezier")
        XCTAssertEqual(curve.map { CurveText.shared.write(easing: $0) }, "cubic-bezier(0.8, 0, 0.1, 1)")
        XCTAssertNil(CurveText.shared.read(text: "hello"))
    }

    func testTheNewPresetsHaveNames() {
        XCTAssertEqual(CurveTextKt.CurvePresets.count, 7)
        for preset in CurveTextKt.CurvePresets { XCTAssertFalse(tr(preset.label).isEmpty) }
    }
}
