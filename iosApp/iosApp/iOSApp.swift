import SwiftUI
import Shared

@main
struct iOSApp: App {
    init() {
        MainViewControllerKt.listenForRestTaps()
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
