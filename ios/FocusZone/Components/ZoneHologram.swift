import RealityKit
import UIKit

@MainActor
enum ZoneHologram {
    static let width: Float = 0.28
    static let depth: Float = 0.38
    static let height: Float = 0.19

    static func make() -> Entity {
        let root = Entity()
        let blue = UIColor(red: 0.16, green: 0.47, blue: 1, alpha: 1)
        let fill = SimpleMaterial(color: blue.withAlphaComponent(0.14), isMetallic: false)
        let edge = UnlitMaterial(color: UIColor(red: 0.72, green: 0.89, blue: 1, alpha: 1))
        let grid = UnlitMaterial(color: blue)
        let white = UnlitMaterial(color: .white)
        let line: Float = 0.002
        let halfWidth = width / 2
        let halfDepth = depth / 2

        addBox(to: root, size: [width, height, depth], at: [0, height / 2, 0], material: fill)
        for y in [line, height] {
            for z in [-halfDepth, halfDepth] {
                addBox(to: root, size: [width, line, line], at: [0, y, z], material: edge)
            }
            for x in [-halfWidth, halfWidth] {
                addBox(to: root, size: [line, line, depth], at: [x, y, 0], material: edge)
                if y == height {
                    for z in [-halfDepth, halfDepth] {
                        addBox(to: root, size: [line, height, line], at: [x, height / 2, z], material: edge)
                    }
                }
            }
        }
        for index in -3...3 {
            let proportion = Float(index) / 4
            addBox(to: root, size: [width, 0.001, 0.001], at: [0, 0.005, halfDepth * proportion], material: grid)
            addBox(to: root, size: [0.001, 0.001, depth], at: [halfWidth * proportion, 0.005, 0], material: grid)
        }

        let lock = Entity()
        lock.position.y = height + 0.07
        root.addChild(lock)
        addBox(to: lock, size: [0.041, 0.027, 0.009], at: [0, 0, 0], material: white)
        for sign: Float in [-1, 1] {
            addBox(to: lock, size: [0.004, 0.012, 0.004], at: [sign * 0.012, 0.017, 0], material: white)
        }
        for index in 0..<8 {
            let angle = (Float(index) + 0.5) * .pi / 8
            let piece = addBox(to: lock, size: [0.006, 0.004, 0.004],
                               at: [cos(angle) * 0.012, 0.022 + sin(angle) * 0.012, 0],
                               material: white)
            piece.orientation = simd_quatf(angle: angle + .pi / 2, axis: [0, 0, 1])
        }
        return root
    }

    @discardableResult
    private static func addBox(to parent: Entity, size: SIMD3<Float>, at point: SIMD3<Float>,
                               material: any Material) -> ModelEntity {
        let mesh = MeshResource.generateBox(width: size.x, height: size.y, depth: size.z)
        let entity = ModelEntity(mesh: mesh, materials: [material])
        entity.position = point
        parent.addChild(entity)
        return entity
    }
}
