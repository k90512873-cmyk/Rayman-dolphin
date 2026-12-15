#pragma once

#include <stdint.h>
#include <stdbool.h>

#ifdef __cplusplus
extern "C" {
#endif

// Инициализация памяти Wii (MEM1 24 MB + MEM2 64 MB) и ядра
bool rw_engine_init(void);

// Загрузка образа игры (.iso, .wbfs, .rvz или main.dol) по пути из iOS
bool rw_engine_load_rom(const char* file_path);

// Выполнение одного кадра эмуляции (60 FPS)
void rw_engine_step_frame(void);

// Передача состояния кнопок Wii Remote / Nunchuk (битовая маска)
void rw_engine_set_input(uint32_t button_mask);

// Получение заголовка загруженной игры (например, "Rayman Origins [SOJE41]")
const char* rw_engine_get_game_title(void);

// Освобождение памяти при закрытии игры
void rw_engine_shutdown(void);

#ifdef __cplusplus
}
#endif
