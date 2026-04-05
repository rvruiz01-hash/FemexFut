import Foundation

@Observable
class AuthViewModel {
    var user: User?
    var isAuthenticated = false
    var isLoading = false
    var errorMessage: String?

    init() {
        // Restore session
        if AuthService.isAuthenticated {
            user = AuthService.getSavedUser()
            isAuthenticated = true
        }
    }

    func login(email: String, password: String) async {
        isLoading = true
        errorMessage = nil
        do {
            let user = try await AuthService.login(email: email, password: password)
            self.user = user
            self.isAuthenticated = true
        } catch {
            errorMessage = error.localizedDescription
        }
        isLoading = false
    }

    func logout() {
        AuthService.logout()
        user = nil
        isAuthenticated = false
    }
}
