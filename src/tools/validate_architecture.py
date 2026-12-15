#!/usr/bin/env python3
"""Validate the MEKOTEK CAD solution graph without requiring Windows or Visual Studio."""

from __future__ import annotations

import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

SRC = Path(__file__).resolve().parents[1]
SLN = SRC / "MekotekCAD.sln"
PROPS = SRC / "Directory.Build.props"
MSBUILD_NS = "http://schemas.microsoft.com/developer/msbuild/2003"

REQUIRED_PROJECTS = {
    "MEKOTEK.CAD.UI",
    "MEKOTEK.CAD.Core",
    "MEKOTEK.CAD.SolidWorks",
    "MEKOTEK.CAD.Drawing",
    "MEKOTEK.CAD.SheetMetal",
    "MEKOTEK.CAD.Export",
    "MEKOTEK.CAD.Assembly",
    "MEKOTEK.CAD.Reporting",
    "MEKOTEK.CAD.Database",
    "MEKOTEK.CAD.AddIn",
    "MEKOTEK.CAD.Tests",
}

errors: list[str] = []
checks = 0


def check(condition: bool, message: str) -> None:
    global checks
    checks += 1
    if not condition:
        errors.append(message)


def local_name(tag: str) -> str:
    return tag.rsplit("}", 1)[-1]


def child_text(element: ET.Element, name: str, default: str = "") -> str:
    for child in element.iter():
        if local_name(child.tag) == name:
            return (child.text or "").strip()
    return default


def parse_project(path: Path) -> ET.Element:
    return ET.parse(path).getroot()


def main() -> int:
    # GitHub Windows runner'larında konsom kod sayfası UTF-8 olmayabilir.
    # Türkçe doğrulama mesajlarının UnicodeEncodeError üretmesini engelle.
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    if hasattr(sys.stderr, "reconfigure"):
        sys.stderr.reconfigure(encoding="utf-8")

    check(SLN.is_file(), f"Çözüm dosyası bulunamadı: {SLN}")
    check(PROPS.is_file(), f"Ortak derleme ayarları bulunamadı: {PROPS}")
    if errors:
        return report()

    props = parse_project(PROPS)
    check(child_text(props, "TargetFramework") == "net48", "Ortak hedef .NET Framework 4.8 (net48) olmalı.")
    check(child_text(props, "PlatformTarget") == "AnyCPU", "COM add-in uyumu için PlatformTarget AnyCPU olmalı.")
    check(child_text(props, "Prefer32Bit").lower() == "false", "Prefer32Bit=false olmalı; x86 zorlaması SolidWorks 2025 x64 süreciyle uyumsuz olabilir.")

    solution_text = SLN.read_text(encoding="utf-8-sig")
    project_paths = re.findall(r'^Project\("[^"]+"\) = "([^"]+)", "([^"]+\.csproj)"', solution_text, re.MULTILINE)
    check(len(project_paths) == len(REQUIRED_PROJECTS), f"Çözümde {len(REQUIRED_PROJECTS)} proje bulunmalı; bulunan={len(project_paths)}.")

    projects: dict[str, Path] = {}
    for name, relative_path in project_paths:
        path = (SRC / relative_path.replace("\\", "/")).resolve()
        check(path.is_file(), f"Proje dosyası bulunamadı: {name} -> {path}")
        if path.is_file():
            projects[name] = path

    check(set(projects) == REQUIRED_PROJECTS, f"Eksik/fazla proje: eksik={sorted(REQUIRED_PROJECTS - set(projects))}, fazla={sorted(set(projects) - REQUIRED_PROJECTS)}")

    graph: dict[str, set[str]] = {}
    for name, path in projects.items():
        root = parse_project(path)
        graph[name] = set()
        for reference in root.iter():
            if local_name(reference.tag) != "ProjectReference":
                continue
            include = reference.attrib.get("Include", "")
            referenced_path = (path.parent / include.replace("\\", "/")).resolve()
            referenced_name = referenced_path.stem
            check(referenced_path.is_file(), f"{name}: bulunmayan proje referansı {include}")
            if referenced_name in projects:
                graph[name].add(referenced_name)

        if name == "MEKOTEK.CAD.UI":
            check(child_text(root, "UseWPF").lower() == "true", "WPF standalone uygulamasında UseWPF=true olmalı.")
            check(child_text(root, "OutputType") == "WinExe", "WPF uygulaması WinExe olmalı.")
        if name == "MEKOTEK.CAD.AddIn":
            check(child_text(root, "UseWPF").lower() == "true", "SolidWorks Add-In WPF Task Pane içermeli.")
            check(child_text(root, "UseWindowsForms").lower() == "true", "SolidWorks Task Pane için Windows Forms interop etkin olmalı.")
        if name == "MEKOTEK.CAD.Core":
            check(not graph[name], "Core hiçbir üst katmana bağımlı olmamalı.")
        if name == "MEKOTEK.CAD.SolidWorks":
            check(graph[name] == {"MEKOTEK.CAD.Core"}, "SolidWorks yalnızca Core katmanına bağımlı olmalı.")

    visiting: set[str] = set()
    visited: set[str] = set()

    def visit(node: str) -> None:
        if node in visiting:
            errors.append(f"Döngüsel proje bağımlılığı: {node}")
            return
        if node in visited:
            return
        visiting.add(node)
        for dependency in graph.get(node, set()):
            visit(dependency)
        visiting.remove(node)
        visited.add(node)

    for project_name in graph:
        visit(project_name)

    service_path = SRC / "MEKOTEK.CAD.SolidWorks" / "SolidWorksService.cs"
    factory_path = SRC / "MEKOTEK.CAD.SolidWorks" / "Com" / "ComApplicationFactory.cs"
    native_com_path = SRC / "MEKOTEK.CAD.SolidWorks" / "Com" / "NativeCom.cs"
    check(service_path.is_file(), "Gerçek SolidWorksService uygulaması bulunamadı.")
    check(factory_path.is_file(), "SolidWorks COM bağlantı fabrikası bulunamadı.")
    check(native_com_path.is_file(), "Doğrudan COM ROT/ProgID köprüsü bulunamadı.")
    solidworks_project = SRC / "MEKOTEK.CAD.SolidWorks" / "MEKOTEK.CAD.SolidWorks.csproj"
    addin_project = SRC / "MEKOTEK.CAD.AddIn" / "MEKOTEK.CAD.AddIn.csproj"
    if solidworks_project.is_file():
        project_text = solidworks_project.read_text(encoding="utf-8-sig")
        check('PackageReference Include="Visiativ.SOLIDWORKS.Interop" Version="33.0.0"' in project_text, "SolidWorks bağlantı projesi 2025 PIA 33.0.0 kullanmalı.")
    if addin_project.is_file():
        project_text = addin_project.read_text(encoding="utf-8-sig")
        check('PackageReference Include="Visiativ.SOLIDWORKS.Interop" Version="33.0.0"' in project_text, "Add-In projesi 2025 PIA 33.0.0 kullanmalı.")
    if service_path.is_file():
        service_text = service_path.read_text(encoding="utf-8-sig")
        check("SldWorks.Application.33" in (SRC / "MEKOTEK.CAD.Core" / "Models" / "SolidWorksVersion.cs").read_text(encoding="utf-8-sig"), "SolidWorks 2025 sürüme özel ProgID tanımlı değil.")
        check("RevisionNumber" in service_text, "Bağlantı gerçek RevisionNumber çağrısı yapmıyor.")
        check("ISldWorks comApplication" in service_text, "SolidWorksService COM çağrıları erken bağlanmış ISldWorks arayüzünü kullanmalı.")
        check("dynamic " not in service_text, "SolidWorksService içinde geç bağlanmış COM çağrısı kaldı.")
        check("StaExecutor" in service_text, "SolidWorksService STA yürütücüsünü kullanmıyor.")
        check("ShutdownOwnedSession" in service_text, "Sahip olunan oturumun güvenli kapanışı tanımlı değil.")
    if factory_path.is_file():
        factory_text = factory_path.read_text(encoding="utf-8-sig")
        check("0x8002802B" in factory_text, "TYPE_E_ELEMENTNOTFOUND için aday devam kontrolü tanımlı değil.")
        check("SldWorks.Application" in factory_text, "Genel SolidWorks ProgID yedek adayı tanımlı değil.")
        check("SolidWorks_PID_" in factory_text, "Süreç bazlı ROT moniker yedeği tanımlı değil.")
        check("Expected2025MajorVersion" in factory_text, "Bağlantı adayları 2025 ana sürümüne göre doğrulanmıyor.")
    if native_com_path.is_file():
        native_com_text = native_com_path.read_text(encoding="utf-8-sig")
        check("oleaut32.dll" in native_com_text and "GetActiveObject" in native_com_text, "Doğrudan COM GetActiveObject köprüsü tanımlı değil.")
        check("EnumRunning" in native_com_text and "GetRunningObjectByDisplayName" in native_com_text, "SolidWorks PID moniker'ları ROT üzerinden aranmalı.")
        check("Marshal.BindToMoniker" not in native_com_text, "SolidWorks PID display name BindToMoniker ile ayrıştırılmamalı.")

    phase1_runtime_projects = [
        SRC / "MEKOTEK.CAD.UI",
        SRC / "MEKOTEK.CAD.AddIn",
        SRC / "MEKOTEK.CAD.Core",
        SRC / "MEKOTEK.CAD.SolidWorks",
    ]
    network_api_markers = ("HttpClient", "WebClient", "WebRequest", "TcpClient", "System.Net.Sockets")
    for runtime_project in phase1_runtime_projects:
        for source_file in runtime_project.rglob("*.cs"):
            if "obj" in source_file.parts or "bin" in source_file.parts:
                continue
            source_text = source_file.read_text(encoding="utf-8-sig")
            found_markers = [marker for marker in network_api_markers if marker in source_text]
            check(not found_markers, f"Aşama 1 çevrimdışı çalışma kodunda ağ istemcisi bulundu: {source_file} ({found_markers})")

    addin_path = SRC / "MEKOTEK.CAD.AddIn" / "MekotekAddin.cs"
    iswaddin_path = SRC / "MEKOTEK.CAD.AddIn" / "ISwAddin.cs"
    itaskpane_path = SRC / "MEKOTEK.CAD.AddIn" / "ITaskpaneView.cs"
    taskpane_path = SRC / "MEKOTEK.CAD.AddIn" / "MekotekTaskPaneControl.xaml"
    register_script = SRC / "tools" / "Register-MEKOTEKAddIn.ps1"
    offline_package_builder = SRC / "tools" / "Build-MEKOTEKOfflinePackage.ps1"
    standalone_installer = SRC / "tools" / "Install-MEKOTEKStandalone.ps1"
    standalone_uninstaller = SRC / "tools" / "Uninstall-MEKOTEKStandalone.ps1"
    offline_installation_guide = SRC.parent / "docs" / "mekotek-cad" / "OFFLINE-INSTALLATION.md"
    workflow_path = SRC.parent / ".github" / "workflows" / "mekotek-cad.yml"
    check(addin_path.is_file(), "SolidWorks COM Add-In giriş sınıfı bulunamadı.")
    check(iswaddin_path.is_file(), "ISwAddin COM sözleşmesi bulunamadı.")
    check(itaskpane_path.is_file(), "Erken bağlanmış ITaskpaneView COM projeksiyonu bulunamadı.")
    check(taskpane_path.is_file(), "SolidWorks Task Pane arayüzü bulunamadı.")
    check(register_script.is_file(), "Add-In kayıt betiği bulunamadı.")
    check(offline_package_builder.is_file(), "Çevrimdışı Windows paketleme betiği bulunamadı.")
    check(standalone_installer.is_file(), "Kullanıcı kapsamlı standalone kurulum betiği bulunamadı.")
    check(standalone_uninstaller.is_file(), "Standalone kaldırma betiği bulunamadı.")
    check(offline_installation_guide.is_file(), "Çevrimdışı kurulum kılavuzu bulunamadı.")
    if workflow_path.is_file():
        workflow_text = workflow_path.read_text(encoding="utf-8-sig")
        check("Build-MEKOTEKOfflinePackage.ps1" in workflow_text, "Windows CI çevrimdışı paketleyiciyi çalıştırmıyor.")
        check("mekotek-cad-phase1-offline-windows-x64" in workflow_text, "Windows CI indirilebilir çevrimdışı paketi yayımlamıyor.")
    if iswaddin_path.is_file():
        iswaddin_text = iswaddin_path.read_text(encoding="utf-8-sig")
        check("DA306A0D-EAC5-4406-8610-B1DA805D9270" in iswaddin_text, "ISwAddin IID doğru tanımlanmamış.")
        check("ConnectToSW" in iswaddin_text and "DisconnectFromSW" in iswaddin_text, "ISwAddin yaşam döngüsü metotları eksik.")
    if itaskpane_path.is_file():
        itaskpane_text = itaskpane_path.read_text(encoding="utf-8-sig")
        check("0EDDBA0E-9B07-419E-A4EA-3409DBF12D40" in itaskpane_text, "ITaskpaneView IID doğru tanımlanmamış.")
        check("InterfaceIsIDispatch" in itaskpane_text, "ITaskpaneView erken bağlanmış IDispatch projeksiyonu kullanmalı.")
        check("DisplayWindowFromHandlex64" in itaskpane_text, "64-bit Task Pane HWND gösterim metodu eksik.")
        check("void ShowView()" in itaskpane_text and "void HideView()" in itaskpane_text and "void DeleteView()" in itaskpane_text, "Task Pane Show/Hide/Delete COM dönüş tipleri void olmalı.")
    if addin_path.is_file():
        addin_text = addin_path.read_text(encoding="utf-8-sig")
        check("ComRegisterFunction" in addin_text and "ComUnregisterFunction" in addin_text, "Add-In COM kayıt/kaldırma işlevleri eksik.")
        check("SetAddinCallbackInfo2" in addin_text, "SolidWorks callback kaydı eksik.")
        check("CreateTaskpaneView2" in addin_text, "SolidWorks Task Pane oluşturma çağrısı eksik.")
        check("(ITaskpaneView)" in addin_text, "Task Pane erken bağlanmış COM arayüzüne dönüştürülmüyor.")
        check("((dynamic)_taskPane).DisplayWindowFromHandlex64" not in addin_text, "Task Pane x64 metodu dynamic çağrılmamalı.")
        check("EnableModelessKeyboardInterop" not in addin_text, "Task Pane ElementHost için WPF Window gerektiren klavye interop çağrısı kullanılmamalı.")
        check("CreateCommandGroup2" in addin_text, "SolidWorks CommandGroup entegrasyonu eksik.")
        check("SolidWorksVersion.Expected2025MajorVersion" in addin_text, "Add-In SolidWorks 2025 sürüm doğrulaması yapmıyor.")
        check("ISldWorks application = (ISldWorks)thisSw" in addin_text, "Add-In host COM nesnesini erken bağlanmış ISldWorks arayüzüne dönüştürmeli.")
        check("((dynamic)" not in addin_text, "Add-In çekirdek SolidWorks çağrılarında late-bound dynamic kullanmamalı.")
        check("ReleaseComObject(application)" not in addin_text, "Add-In host sahipliğindeki ISldWorks COM nesnesini serbest bırakmamalı.")

    for name, path in projects.items():
        if name in {"MEKOTEK.CAD.Core", "MEKOTEK.CAD.SolidWorks", "MEKOTEK.CAD.UI", "MEKOTEK.CAD.AddIn"}:
            for source_file in path.parent.rglob("*.cs"):
                if "obj" in source_file.parts or "bin" in source_file.parts:
                    continue
                text = source_file.read_text(encoding="utf-8-sig")
                check("NotImplementedException" not in text, f"Tamamlanmış gibi gösterilen placeholder bulundu: {source_file}")

    return report()


def report() -> int:
    if errors:
        print(f"MIMARI DOĞRULAMA BAŞARISIZ ({len(errors)} hata)", file=sys.stderr)
        for error in errors:
            print(" - " + error, file=sys.stderr)
        return 1

    print(f"MIMARI DOĞRULAMA BAŞARILI: {checks} kontrol geçti.")
    print(" - 11 proje, .NET Framework 4.8, AnyCPU, Prefer32Bit=false")
    print(" - Proje bağımlılık grafiği döngüsüz")
    print(" - SolidWorks 2025 / RevisionNumber 33 / STA yürütücüsü mevcut")
    print(" - Aşama 1 uygulama kodunda çevrimiçi ağ istemcisi yok")
    print(" - Windows çevrimdışı kurulum paketi ve kullanıcı kapsamlı standalone betikleri mevcut")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
