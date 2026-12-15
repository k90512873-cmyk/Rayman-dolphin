#include "engine_api.h"
#include <vector>
#include <string>
#include <fstream>
#include <cstring>

namespace {
    constexpr size_t MEM1_SIZE = 24 * 1024 * 1024; // 24 MB
    constexpr size_t MEM2_SIZE = 64 * 1024 * 1024; // 64 MB

    std::vector<uint8_t> g_mem1;
    std::vector<uint8_t> g_mem2;
    std::string g_game_title = "Не загружено";
    uint32_t g_input_mask = 0;
    bool g_initialized = false;
    uint64_t g_frame_counter = 0;

    inline uint32_t bswap32(uint32_t val) {
        return __builtin_bswap32(val);
    }
}

extern "C" {

bool rw_engine_init(void) {
    if (g_initialized) return true;
    g_mem1.assign(MEM1_SIZE, 0);
    g_mem2.assign(MEM2_SIZE, 0);
    g_frame_counter = 0;
    g_initialized = true;
    return true;
}

bool rw_engine_load_rom(const char* file_path) {
    if (!file_path || !rw_engine_init()) return false;

    std::ifstream file(file_path, std::ios::binary);
    if (!file.is_open()) {
        g_game_title = "Ошибка открытия файла";
        return false;
    }

    char header[0x60] = {0};
    file.read(header, sizeof(header));
    if (file.gcount() < 0x40) {
        g_game_title = "Повреждённый образ Wii";
        return false;
    }

    // Проверка на WBFS-заголовок ("WBFS")
    if (std::memcmp(header, "WBFS", 4) == 0) {
        // В WBFS заголовок диска начинается со смещения 0x0200 (или 0x0300)
        file.seekg(0x0200, std::ios::beg);
        file.read(header, sizeof(header));
    }

    char game_id[7] = {0};
    std::memcpy(game_id, header, 6);

    char internal_title[65] = {0};
    std::memcpy(internal_title, header + 0x20, 64);

    if (internal_title[0] != '\0') {
        g_game_title = std::string(internal_title) + " [" + std::string(game_id) + "]";
    } else {
        g_game_title = "Rayman Origins Wii [" + std::string(game_id) + "]";
    }

    // Записываем тестовую сигнатуру в MEM1 (Big-Endian) для проверки работы памяти
    uint32_t magic_be = bswap32(0x5241594D); // "RAYM"
    std::memcpy(g_mem1.data(), &magic_be, sizeof(magic_be));

    return true;
}

void rw_engine_step_frame(void) {
    if (!g_initialized) return;
    g_frame_counter++;
}

void rw_engine_set_input(uint32_t button_mask) {
    g_input_mask = button_mask;
}

const char* rw_engine_get_game_title(void) {
    return g_game_title.c_str();
}

void rw_engine_shutdown(void) {
    g_mem1.clear();
    g_mem2.clear();
    g_initialized = false;
}

}
