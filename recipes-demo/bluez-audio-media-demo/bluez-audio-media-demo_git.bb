SUMMARY = "Flutter BLE Audio Controller - bluez_media_native example"
DESCRIPTION = "Flutter BLE audio example app using bluez_media_native native library"

HOMEPAGE = "https://github.com/jaydon2020/bluez_media_native"
LICENSE = "CLOSED"

SECTION = "graphics"

# FIX 1: Explicitly set destsuffix=src to prevent Yocto from moving the git folder
SRC_URI = " \
    git://github.com/jaydon2020/bluez_media_native.git;protocol=https;branch=main;name=bluez;destsuffix=src \
    git://github.com/Kistler-Group/sdbus-cpp.git;protocol=https;branch=master;destsuffix=src/native/third_party/sdbus-cpp;name=sdbus \
"

SRCREV_FORMAT = "bluez_sdbus"
SRCREV_bluez = "${AUTOREV}"
SRCREV_sdbus = "ca69493b2084ce9dbeb59943102dd1859b0672d3"

# FIX 2: Point S to the new 'src' destination suffix layout
S = "${UNPACKDIR}/src/example/flutter_ble_audio"

inherit flutter-app agl-app pkgconfig

DEPENDS += " \
    glib-2.0 \
    dbus \
    bluez5 \
    pkgconfig-native \
    cmake-native \
    ninja-native \
"

RDEPENDS:${PN} += " \
    bluez5 \
"

PUBSPEC_APPNAME = "flutter_ble_audio"
PUBSPEC_IGNORE_LOCKFILE = "1"

FLUTTER_APPLICATION_INSTALL_PREFIX = "/usr/share/flutter"

AGL_APP_TEMPLATE = "agl-app-flutter"
AGL_APP_NAME = "BLE Audio"
AGL_APP_ID = "flutter_ble_audio"

do_fix_pubspec() {
    # FIX 3: Update paths from /git/ to /src/
    mkdir -p ${S}/local_bluez_nc
    cp -rf ${UNPACKDIR}/src/lib          ${S}/local_bluez_nc/
    cp -f  ${UNPACKDIR}/src/pubspec.yaml ${S}/local_bluez_nc/

    # Point pubspec.yaml to the local copy instead of path: ../..
    sed -i "s|path: \.\./\.\.|path: ./local_bluez_nc|g" ${S}/pubspec.yaml

    rm -rf ${S}/.dart_tool
}

addtask do_fix_pubspec before do_archive_pub_cache after do_patch

do_compile_native() {
    # Build libbluez_nc.so from native/ in the repo root
    export CXX="${CXX} ${CXXFLAGS} ${LDFLAGS}"
    export CC="${CC} ${CFLAGS} ${LDFLAGS}"
    export PKG_CONFIG_PATH="${PKG_CONFIG_DIR}:${PKG_CONFIG_PATH}"

    # FIX 4: Update paths from /git/ to /src/
    cd ${UNPACKDIR}/src
    cmake -B build native/ -GNinja \
        -DCMAKE_BUILD_TYPE=Release \
        -DCMAKE_SYSROOT=${STAGING_DIR_TARGET}
    cmake --build build --parallel ${@oe.utils.parallel_make_argument(d, '-j %d')}
}

addtask do_compile_native before do_compile after do_configure

do_install:append() {
    # Install libbluez_media_native.so so it can be found at runtime
    # FIX 5: Update paths from /git/ to /src/
    install -d ${D}${libdir}
    install -m 0755 ${UNPACKDIR}/src/build/libbluez_media_native.so ${D}${libdir}/

    # Wrapper script that sets BLUEZ_MEDIA_LIB before launching the app
    install -d ${D}${bindir}
    cat > ${D}${bindir}/flutter-ble-audio << 'EOF'
#!/bin/sh
export BLUEZ_MEDIA_LIB=/usr/lib/libbluez_media_native.so
exec /usr/share/flutter/flutter_ble_audio/flutter_ble_audio "$@"
EOF
    chmod 0755 ${D}${bindir}/flutter-ble-audio
}

FILES_SOLIBSDEV = ""
FILES:${PN} += " \
    ${libdir}/libbluez_media_native.so* \
    ${bindir}/flutter-ble-audio \
"

INSANE_SKIP:${PN}-dbg += "buildpaths"
