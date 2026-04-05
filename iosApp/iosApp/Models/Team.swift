import Foundation

struct Team: Codable, Identifiable {
    let id: String
    let tenantId: String?
    let name: String
    let shortName: String?
    let logoUrl: String?
    let colors: TeamColors?
    let delegateId: String?
    let isActive: Bool?
    let createdAt: String?
    let updatedAt: String?
}

struct TeamColors: Codable {
    let primary: String?
    let secondary: String?
}
