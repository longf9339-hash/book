cmake_minimum_required(VERSION 3.22.1)
project(LeafMobi C)
set(CMAKE_C_STANDARD 99)
set(SRC "${CMAKE_CURRENT_SOURCE_DIR}/libmobi/src")
add_library(mobi SHARED
    ${SRC}/buffer.c ${SRC}/compression.c ${SRC}/debug.c ${SRC}/index.c
    ${SRC}/memory.c ${SRC}/meta.c ${SRC}/parse_rawml.c ${SRC}/read.c
    ${SRC}/structure.c ${SRC}/util.c ${SRC}/write.c)
target_include_directories(mobi PUBLIC ${SRC})
target_compile_definitions(mobi PRIVATE PACKAGE_VERSION="0.12" HAVE_UNISTD_H HAVE_STRDUP MOBI_INLINE=inline)
target_link_libraries(mobi PRIVATE z)
add_library(leafmobi SHARED leafmobi.c)
target_link_libraries(leafmobi PRIVATE mobi)
