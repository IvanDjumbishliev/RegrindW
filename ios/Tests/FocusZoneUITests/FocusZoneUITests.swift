import XCTest

final class FocusZoneUITests: XCTestCase {
    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    func testAccessibleEndSessionAndMovementWarning() {
        let app = launchPreview()
        app.buttons["start-focus"].tap()
        XCTAssertTrue(app.staticTexts["SIMULATOR PREVIEW"].waitForExistence(timeout: 4))
        app.buttons["place-zone"].tap()
        app.buttons["confirm-zone"].tap()
        app.buttons["mock-place"].tap()
        XCTAssertTrue(app.staticTexts["Locked in"].waitForExistence(timeout: 4))
        XCTAssertTrue(app.descendants(matching: .any)["focus-countdown"].firstMatch.exists)
        app.buttons["mock-pickup"].tap()
        XCTAssertTrue(app.staticTexts["No phone allowed"].waitForExistence(timeout: 4))
        XCTAssertEqual(app.staticTexts["remaining-chances"].label, "1 chance left")
        app.buttons["mock-return"].tap()
        XCTAssertTrue(app.staticTexts["Locked in"].waitForExistence(timeout: 4))
        app.buttons["end-session"].tap()
        app.buttons["End session now"].tap()
        XCTAssertTrue(app.staticTexts["Session ended"].waitForExistence(timeout: 4))
        app.buttons["return-home"].tap()
        XCTAssertTrue(app.buttons["start-focus"].waitForExistence(timeout: 4))
    }

    func testScreenTimePermissionIsNotSimulated() {
        let app = launchPreview()
        let restrictions = app.buttons["app-restrictions"]
        for _ in 0..<4 where !restrictions.isHittable { app.swipeUp() }
        XCTAssertTrue(restrictions.isHittable)
        restrictions.tap()
        XCTAssertTrue(app.staticTexts["Screen Time unavailable on this device."].waitForExistence(timeout: 4))
        XCTAssertFalse(app.buttons["choose-blocked-apps"].exists)
    }

    func testDashboardAccessibilityLabels() throws {
        let app = launchPreview()
        XCTAssertTrue(app.buttons["start-focus"].exists)
        XCTAssertTrue(app.buttons["25 minute preset"].exists)
        try app.performAccessibilityAudit(for: [.sufficientElementDescription])
    }

    private func launchPreview() -> XCUIApplication {
        let app = XCUIApplication()
        app.launchArguments += ["-focus-zone-preview"]
        app.launch()
        return app
    }
}
