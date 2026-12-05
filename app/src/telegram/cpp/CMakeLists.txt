# Capa 3 de la clave oficial (decisión del proyecto, 4 dic 2026): la clave vive en código nativo.
# Solo se compila con -Parviko.claveOficial=true. clave.h lo genera Gradle en build/ (nunca en Git).
cmake_minimum_required(VERSION 3.22.1)
project(arvk C)
add_library(arvk SHARED arvk.c)
target_include_directories(arvk PRIVATE ${ARVIKO_GEN})
target_compile_options(arvk PRIVATE -O2 -fvisibility=hidden -fno-unwind-tables -fno-asynchronous-unwind-tables)
target_link_options(arvk PRIVATE -s -Wl,--gc-sections -Wl,--exclude-libs,ALL)
