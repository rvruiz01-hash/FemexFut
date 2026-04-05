import SwiftUI

extension Color {
    static let primaryGreen = Color(red: 22/255, green: 163/255, blue: 74/255)    // #16a34a
    static let primaryDark = Color(red: 27/255, green: 94/255, blue: 32/255)       // #1B5E20
    static let primaryLight = Color(red: 200/255, green: 230/255, blue: 201/255)   // #C8E6C9
    static let backgroundGray = Color(red: 249/255, green: 250/255, blue: 251/255) // #f9fafb
}

extension Color {
    init(hex: String) {
        let hex = hex.trimmingCharacters(in: CharacterSet.alphanumerics.inverted)
        var int: UInt64 = 0
        Scanner(string: hex).scanHexInt64(&int)
        let a, r, g, b: UInt64
        switch hex.count {
        case 3:
            (a, r, g, b) = (255, (int >> 8) * 17, (int >> 4 & 0xF) * 17, (int & 0xF) * 17)
        case 6:
            (a, r, g, b) = (255, int >> 16, int >> 8 & 0xFF, int & 0xFF)
        case 8:
            (a, r, g, b) = (int >> 24, int >> 16 & 0xFF, int >> 8 & 0xFF, int & 0xFF)
        default:
            (a, r, g, b) = (255, 0, 0, 0)
        }
        self.init(
            .sRGB,
            red: Double(r) / 255,
            green: Double(g) / 255,
            blue: Double(b) / 255,
            opacity: Double(a) / 255
        )
    }
}
