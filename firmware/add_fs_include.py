Import("env")
import os

fw_dir = env.PioPlatform().get_package_dir("framework-arduinoespressif32")
if fw_dir:
    fs_inc = os.path.join(fw_dir, "libraries", "FS", "src")
    if os.path.isdir(fs_inc):
        env.Append(CPPPATH=[fs_inc])
