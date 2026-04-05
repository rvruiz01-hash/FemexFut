import Foundation

struct User: Codable, Identifiable {
    let id: String
    let tenantId: String?
    let email: String
    let name: String
    let role: String
    let avatarUrl: String?
    let isActive: Bool?
    let createdAt: String?
}

struct LoginRequest: Codable {
    let email: String
    let password: String
}

struct AuthResponse: Codable {
    let accessToken: String
    let refreshToken: String
    let user: User
}
