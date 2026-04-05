import Foundation

enum AuthService {
    static func login(email: String, password: String) async throws -> User {
        let body = LoginRequest(email: email, password: password)
        let response: APIResponse<AuthResponse> = try await APIClient.shared.post("/auth/login", body: body)

        // Save tokens
        KeychainHelper.save(response.data.accessToken, for: KeychainHelper.accessTokenKey)
        KeychainHelper.save(response.data.refreshToken, for: KeychainHelper.refreshTokenKey)

        // Save user
        if let userData = try? JSONEncoder().encode(response.data.user) {
            KeychainHelper.save(String(data: userData, encoding: .utf8) ?? "", for: KeychainHelper.userKey)
        }

        return response.data.user
    }

    static func logout() {
        KeychainHelper.delete(for: KeychainHelper.accessTokenKey)
        KeychainHelper.delete(for: KeychainHelper.refreshTokenKey)
        KeychainHelper.delete(for: KeychainHelper.userKey)
    }

    static func getSavedUser() -> User? {
        guard let userString = KeychainHelper.read(for: KeychainHelper.userKey),
              let data = userString.data(using: .utf8) else { return nil }
        return try? JSONDecoder().decode(User.self, from: data)
    }

    static var isAuthenticated: Bool {
        KeychainHelper.read(for: KeychainHelper.accessTokenKey) != nil
    }
}
