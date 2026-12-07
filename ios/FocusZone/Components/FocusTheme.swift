import SwiftUI
import UIKit

enum FocusTheme {
    static let primary = Color(red: 0, green: 0.333, blue: 1)
    static let bright = Color(red: 0.16, green: 0.474, blue: 1)
    static let background = adaptive(dark: (8, 9, 12), light: (244, 247, 252))
    static let surface = adaptive(dark: (21, 23, 29), light: (255, 255, 255))
    static let secondary = adaptive(dark: (146, 152, 166), light: (77, 89, 113))
    static let line = adaptive(dark: (44, 49, 64), light: (219, 226, 238))
    static let overline = adaptive(dark: (154, 189, 255), light: (0, 62, 187))

    private static func adaptive(dark: (Int, Int, Int), light: (Int, Int, Int)) -> Color {
        Color(uiColor: UIColor { traits in
            let rgb = traits.userInterfaceStyle == .dark ? dark : light
            return UIColor(red: CGFloat(rgb.0) / 255, green: CGFloat(rgb.1) / 255,
                           blue: CGFloat(rgb.2) / 255, alpha: 1)
        })
    }

    static func time(_ seconds: TimeInterval) -> String {
        let value = Int(max(0, seconds).rounded(.up))
        return String(format: "%02d:%02d", value / 60, value % 60)
    }

    static func duration(_ seconds: TimeInterval) -> String {
        let minutes = Int(max(0, seconds) / 60)
        if minutes == 0 && seconds > 0 { return "<1 min" }
        if minutes >= 60 { return "\(minutes / 60)h \(minutes % 60)m" }
        return "\(minutes) min"
    }
}

extension View {
    func focusCard() -> some View {
        padding(18)
            .background(FocusTheme.surface, in: RoundedRectangle(cornerRadius: 22))
            .overlay(RoundedRectangle(cornerRadius: 22).strokeBorder(FocusTheme.line))
    }
}

struct FocusButtonStyle: ButtonStyle {
    var primary = true
    @Environment(\.isEnabled) private var enabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.headline)
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity, minHeight: 52)
            .padding(.horizontal, 12)
            .foregroundStyle(primary ? Color.white : Color.primary)
            .background(primary ? FocusTheme.primary : FocusTheme.surface, in: RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(primary ? .clear : FocusTheme.line))
            .opacity(enabled ? (configuration.isPressed ? 0.8 : 1) : 0.50)
    }
}

struct Eyebrow: View {
    let text: String
    var tint = FocusTheme.overline

    init(_ text: String, tint: Color = FocusTheme.overline) {
        self.text = text
        self.tint = tint
    }

    var body: some View {
        Text(text).font(.caption2.weight(.bold)).tracking(2.1).foregroundStyle(tint)
    }
}

struct FocusLogo: View {
    var body: some View {
        Image(systemName: "viewfinder")
            .font(.system(size: 23, weight: .semibold))
            .overlay(Image(systemName: "diamond.fill").font(.system(size: 7)))
            .foregroundStyle(.white)
            .frame(width: 46, height: 46)
            .background(FocusTheme.primary, in: RoundedRectangle(cornerRadius: 14))
            .accessibilityHidden(true)
    }
}
