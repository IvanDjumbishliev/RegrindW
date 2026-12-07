// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "FocusZoneCore",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "FocusZoneCore", targets: ["FocusZoneCore"])],
    targets: [
        .target(name: "FocusZoneCore", path: "FocusZone/Core"),
        .testTarget(name: "FocusZoneCoreTests", dependencies: ["FocusZoneCore"],
                    path: "Tests/FocusZoneCoreTests")
    ]
)
