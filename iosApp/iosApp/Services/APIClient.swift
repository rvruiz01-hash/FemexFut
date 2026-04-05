import Foundation

enum APIError: LocalizedError {
    case invalidURL
    case invalidResponse
    case unauthorized
    case serverError(Int, String?)
    case decodingError(Error)
    case networkError(Error)

    var errorDescription: String? {
        switch self {
        case .invalidURL: return "URL invalida"
        case .invalidResponse: return "Respuesta invalida del servidor"
        case .unauthorized: return "Sesion expirada"
        case .serverError(let code, let msg): return msg ?? "Error del servidor (\(code))"
        case .decodingError: return "Error procesando datos"
        case .networkError(let err): return err.localizedDescription
        }
    }
}

@Observable
class APIClient {
    static let shared = APIClient()

    #if targetEnvironment(simulator)
    private let baseURL = "http://localhost:8080/api/v1"
    #else
    private let baseURL = "http://localhost:8080/api/v1"
    #endif

    private let session: URLSession
    private let decoder: JSONDecoder

    private init() {
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 30
        session = URLSession(configuration: config)
        decoder = JSONDecoder()
        decoder.keyDecodingStrategy = .convertFromSnakeCase
    }

    // MARK: - Generic Request

    func request<T: Codable>(_ method: String, path: String, body: Encodable? = nil, authenticated: Bool = true) async throws -> T {
        guard let url = URL(string: "\(baseURL)\(path)") else {
            throw APIError.invalidURL
        }

        var request = URLRequest(url: url)
        request.httpMethod = method
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")

        if authenticated, let token = KeychainHelper.read(for: KeychainHelper.accessTokenKey) {
            request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        }

        if let body = body {
            let encoder = JSONEncoder()
            encoder.keyEncodingStrategy = .convertToSnakeCase
            request.httpBody = try encoder.encode(AnyEncodable(body))
        }

        let (data, response): (Data, URLResponse)
        do {
            (data, response) = try await session.data(for: request)
        } catch {
            throw APIError.networkError(error)
        }

        guard let httpResponse = response as? HTTPURLResponse else {
            throw APIError.invalidResponse
        }

        if httpResponse.statusCode == 401 && authenticated {
            // Try refresh
            let refreshed = await refreshToken()
            if refreshed {
                return try await self.request(method, path: path, body: body, authenticated: true)
            } else {
                throw APIError.unauthorized
            }
        }

        guard (200...299).contains(httpResponse.statusCode) else {
            let errorMsg = String(data: data, encoding: .utf8)
            throw APIError.serverError(httpResponse.statusCode, errorMsg)
        }

        do {
            return try decoder.decode(T.self, from: data)
        } catch {
            throw APIError.decodingError(error)
        }
    }

    // MARK: - Convenience Methods

    func get<T: Codable>(_ path: String) async throws -> T {
        try await request("GET", path: path)
    }

    func post<T: Codable>(_ path: String, body: Encodable? = nil) async throws -> T {
        try await request("POST", path: path, body: body)
    }

    func put<T: Codable>(_ path: String, body: Encodable? = nil) async throws -> T {
        try await request("PUT", path: path, body: body)
    }

    func delete<T: Codable>(_ path: String) async throws -> T {
        try await request("DELETE", path: path)
    }

    // MARK: - Token Refresh

    private func refreshToken() async -> Bool {
        guard let refreshToken = KeychainHelper.read(for: KeychainHelper.refreshTokenKey) else {
            return false
        }

        guard let url = URL(string: "\(baseURL)/auth/refresh") else { return false }

        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")

        let body = ["refreshToken": refreshToken]
        request.httpBody = try? JSONEncoder().encode(body)

        do {
            let (data, response) = try await session.data(for: request)
            guard let http = response as? HTTPURLResponse, http.statusCode == 200 else {
                return false
            }
            let authResponse = try decoder.decode(APIResponse<AuthResponse>.self, from: data)
            KeychainHelper.save(authResponse.data.accessToken, for: KeychainHelper.accessTokenKey)
            KeychainHelper.save(authResponse.data.refreshToken, for: KeychainHelper.refreshTokenKey)
            return true
        } catch {
            return false
        }
    }
}

// MARK: - AnyEncodable wrapper

private struct AnyEncodable: Encodable {
    private let _encode: (Encoder) throws -> Void

    init(_ wrapped: Encodable) {
        _encode = wrapped.encode
    }

    func encode(to encoder: Encoder) throws {
        try _encode(encoder)
    }
}
