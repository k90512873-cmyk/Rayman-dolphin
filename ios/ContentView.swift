import SwiftUI
import UniformTypeIdentifiers

struct ContentView: View {
    @State private var isPickerPresented = false
    @State private var isEmulating = false
    @State private var gameTitle = "Rayman Origins Wii"
    @State private var errorMessage: String?
    @State private var buttonMask: UInt32 = 0

    var body: some View {
        ZStack {
            if isEmulating {
                emulationScreen
            } else {
                launcherScreen
            }
        }
        .fileImporter(
            isPresented: $isPickerPresented,
            allowedContentTypes: [.data, .item],
            allowsMultipleSelection: false
        ) { result in
            handleSelectedFile(result)
        }
    }

    private var launcherScreen: some View {
        VStack(spacing: 24) {
            Spacer()
            Image(systemName: "gamecontroller.fill")
                .font(.system(size: 64))
                .foregroundColor(.yellow)

            Text("RaymanWii iOS")
                .font(.largeTitle.bold())

            Text("Выберите образ игры (.iso, .wbfs, .rvz или main.dol)")
                .font(.subheadline)
                .foregroundColor(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal)

            Button(action: { isPickerPresented = true }) {
                Label("Выбрать образ Wii", systemImage: "folder.badge.plus")
                    .font(.headline)
                    .padding()
                    .frame(maxWidth: 280)
                    .background(Color.blue)
                    .foregroundColor(.white)
                    .cornerRadius(14)
            }

            if let errorMessage = errorMessage {
                Text(errorMessage)
                    .foregroundColor(.red)
                    .font(.footnote)
                    .padding(.horizontal)
            }
            Spacer()
        }
    }

    private var emulationScreen: some View {
        ZStack {
            MetalGameView()
                .ignoresSafeArea()

            VStack {
                HStack {
                    Text(gameTitle)
                        .font(.caption.bold())
                        .padding(8)
                        .background(Color.black.opacity(0.6))
                        .cornerRadius(8)

                    Spacer()

                    Button("Выход") {
                        rw_engine_shutdown()
                        isEmulating = false
                    }
                    .font(.caption.bold())
                    .padding(8)
                    .background(Color.red.opacity(0.8))
                    .foregroundColor(.white)
                    .cornerRadius(8)
                }
                .padding()

                Spacer()

                // Сенсорное управление Wii Remote (горизонтальный хват)
                HStack {
                    dpadControls
                    Spacer()
                    actionButtons
                }
                .padding(.horizontal, 28)
                .padding(.bottom, 20)
            }
        }
    }

    private var dpadControls: some View {
        VStack(spacing: 6) {
            padButton(label: "▲", bit: 1 << 0)
            HStack(spacing: 24) {
                padButton(label: "◀", bit: 1 << 2)
                padButton(label: "▶", bit: 1 << 3)
            }
            padButton(label: "▼", bit: 1 << 1)
        }
    }

    private var actionButtons: some View {
        HStack(spacing: 16) {
            padButton(label: "B", bit: 1 << 5)
            padButton(label: "A", bit: 1 << 4)
            padButton(label: "1", bit: 1 << 6)
            padButton(label: "2", bit: 1 << 7)
        }
    }

    private func padButton(label: String, bit: UInt32) -> some View {
        Text(label)
            .font(.headline.bold())
            .frame(width: 52, height: 52)
            .background(Color.white.opacity(0.22))
            .foregroundColor(.white)
            .clipShape(Circle())
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { _ in
                        buttonMask |= bit
                        rw_engine_set_input(buttonMask)
                    }
                    .onEnded { _ in
                        buttonMask &= ~bit
                        rw_engine_set_input(buttonMask)
                    }
            )
    }

    private func handleSelectedFile(_ result: Result<[URL], Error>) {
        switch result {
        case .success(let urls):
            guard let url = urls.first else { return }
            let accessGranted = url.startAccessingSecurityScopedResource()
            defer {
                if accessGranted { url.stopAccessingSecurityScopedResource() }
            }

            // Копируем файл во временную папку песочницы iOS, чтобы C++ ifstream мог свободно читать его
            let tempDest = FileManager.default.temporaryDirectory.appendingPathComponent(url.lastPathComponent)
            try? FileManager.default.removeItem(at: tempDest)
            do {
                try FileManager.default.copyItem(at: url, to: tempDest)
            } catch {
                errorMessage = "Ошибка копирования файла: \(error.localizedDescription)"
                return
            }

            if rw_engine_load_rom(tempDest.path) {
                if let cTitle = rw_engine_get_game_title() {
                    gameTitle = String(cString: cTitle)
                }
                errorMessage = nil
                isEmulating = true
            } else {
                errorMessage = "Не удалось распознать образ Wii (.iso / .wbfs / .rvz)"
            }

        case .failure(let error):
            errorMessage = "Ошибка выбора файла: \(error.localizedDescription)"
        }
    }
}
