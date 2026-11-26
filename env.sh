#!/usr/bin/env bash
# 项目环境约束：所有缓存与临时目录锁定在 F 盘项目内，禁止任何项目产出落到 C 盘。
# 用法：每条构建命令前先 source 本文件，例如：
#   source env.sh && cd backend && mvn clean compile

export PROJ_ROOT="F:/ssd/产业数据库与人才需求预测系统"
export CACHE_ROOT="$PROJ_ROOT/.cache"

# Java 8 JDK（C-02 约束）；系统默认 JAVA_HOME 误指向 JRE8，此处覆盖为含编译器的 JDK8
export JAVA_HOME="C:/Program Files/Java/jdk1.8.0_261"
export PATH="$JAVA_HOME/bin:$PATH"

# 通用临时目录（Windows 原生程序接受正斜杠路径）
export TEMP="$CACHE_ROOT/tmp"
export TMP="$CACHE_ROOT/tmp"
export TMPDIR="$CACHE_ROOT/tmp"

# Maven：本地仓库 + JVM 临时目录 + 编码
export MAVEN_OPTS="-Dmaven.repo.local=$CACHE_ROOT/maven-repo -Djava.io.tmpdir=$CACHE_ROOT/tmp -Dfile.encoding=UTF-8 $MAVEN_OPTS"

# npm：缓存 / 全局包 / 临时目录
export npm_config_cache="$CACHE_ROOT/npm-cache"
export npm_config_prefix="$CACHE_ROOT/npm-prefix"
export npm_config_tmp="$CACHE_ROOT/tmp"

# 实现语言统一 Java（D-11，2026-11-23）：已取消 Python 服务、venv、pip/pycache 配置
# 原 ai-service/ 与 .cache/venv 已移除；AI 适配层并入后端 com.njivt.talent.ai 模块
