#!/usr/bin/env python3
"""Give the launcher's texts and web pages the name smackleOS.
smackle-brand.py TREE    TREE holds res/strings, res/web or both

Changes what a person reads. File names, folders, settings keys and network
protocols keep the names ZyperOS gave them. The credit to ZyperOS stays."""
import pathlib
import re
import sys

REPO = 'nored/smackleOS'
LANGS = ('en', 'zh-Hans', 'es', 'pt-BR', 'fr', 'de', 'ja', 'it', 'vi', 'ko')
NAME = dict.fromkeys(LANGS, 'Smackle')
STORY = {
    'en': "This is Smackle, my future dachshund.\\n\\nsmackleOS is a fork of ZyperOS by Tarik Caramanico, changed for the Anbernic RG Rotate. The ZyperOS project does not make or support it.\\n\\nBoth are free software under the GNU GPL, version 3.\\n\\ngithub.com/tarikbc/ZyperOS\\ngithub.com/" + REPO,
    'zh-Hans': "这是 Smackle，我未来的腊肠犬。\\n\\nsmackleOS 是 Tarik Caramanico 的 ZyperOS 的分支，为 Anbernic RG Rotate 修改。它不由 ZyperOS 项目制作或支持。\\n\\n两者都是采用 GNU GPL 第 3 版的自由软件。\\n\\ngithub.com/tarikbc/ZyperOS\\ngithub.com/" + REPO,
    'es': "Este es Smackle, mi futuro perro salchicha.\\n\\nsmackleOS es un fork de ZyperOS, de Tarik Caramanico, modificado para la Anbernic RG Rotate. El proyecto ZyperOS no lo desarrolla ni le da soporte.\\n\\nAmbos son software libre bajo la GNU GPL, versión 3.\\n\\ngithub.com/tarikbc/ZyperOS\\ngithub.com/" + REPO,
    'pt-BR': "Este é o Smackle, meu futuro dachshund.\\n\\nO smackleOS é um fork do ZyperOS, de Tarik Caramanico, modificado para o Anbernic RG Rotate. O projeto ZyperOS não o desenvolve nem dá suporte a ele.\\n\\nOs dois são software livre sob a GNU GPL, versão 3.\\n\\ngithub.com/tarikbc/ZyperOS\\ngithub.com/" + REPO,
    'fr': "Voici Smackle, mon futur teckel.\\n\\nsmackleOS est un fork de ZyperOS, de Tarik Caramanico, modifié pour l'Anbernic RG Rotate. Le projet ZyperOS ne le développe pas et ne l'assiste pas.\\n\\nLes deux sont des logiciels libres sous GNU GPL, version 3.\\n\\ngithub.com/tarikbc/ZyperOS\\ngithub.com/" + REPO,
    'de': "Das ist Smackle, mein zukünftiger Dackel.\\n\\nsmackleOS ist ein Fork von ZyperOS von Tarik Caramanico, angepasst an den Anbernic RG Rotate. Das ZyperOS-Projekt entwickelt und unterstützt ihn nicht.\\n\\nBeide sind freie Software unter der GNU GPL, Version 3.\\n\\ngithub.com/tarikbc/ZyperOS\\ngithub.com/" + REPO,
    'ja': "この子は Smackle。いつか迎えるダックスフントです。\\n\\nsmackleOS は、Tarik Caramanico の ZyperOS を Anbernic RG Rotate 向けに変更したフォークです。ZyperOS プロジェクトによる開発やサポートはありません。\\n\\nどちらも GNU GPL バージョン 3 の自由ソフトウェアです。\\n\\ngithub.com/tarikbc/ZyperOS\\ngithub.com/" + REPO,
    'it': "Questo è Smackle, il mio futuro bassotto.\\n\\nsmackleOS è un fork di ZyperOS, di Tarik Caramanico, modificato per l'Anbernic RG Rotate. Il progetto ZyperOS non lo sviluppa e non lo supporta.\\n\\nEntrambi sono software libero con licenza GNU GPL, versione 3.\\n\\ngithub.com/tarikbc/ZyperOS\\ngithub.com/" + REPO,
    'vi': "Đây là Smackle, chú chó lạp xưởng tương lai của tôi.\\n\\nsmackleOS là một nhánh của ZyperOS do Tarik Caramanico tạo ra, được sửa đổi cho Anbernic RG Rotate. Dự án ZyperOS không phát triển hay hỗ trợ hệ thống này.\\n\\nCả hai đều là phần mềm tự do theo GNU GPL, phiên bản 3.\\n\\ngithub.com/tarikbc/ZyperOS\\ngithub.com/" + REPO,
    'ko': "얘는 Smackle, 미래의 제 닥스훈트예요.\\n\\nsmackleOS는 Tarik Caramanico의 ZyperOS를 Anbernic RG Rotate에 맞게 수정한 포크입니다. ZyperOS 프로젝트가 개발하거나 지원하지 않습니다.\\n\\n둘 다 GNU GPL 버전 3을 따르는 자유 소프트웨어입니다.\\n\\ngithub.com/tarikbc/ZyperOS\\ngithub.com/" + REPO}
# Texts about ZyperOS Installer, its update program and other handhelds, one for
# each of LANGS
TEXTS = {
    'usbdrive.installer': (
        "To update smackleOS, copy the update file to the Update folder.",
        "要更新 smackleOS，请将更新文件复制到 Update 文件夹。",
        "Para actualizar smackleOS, copia el archivo de actualización en la carpeta Update.",
        "Para atualizar o smackleOS, copie o arquivo de atualização para a pasta Update.",
        "Pour mettre à jour smackleOS, copiez le fichier de mise à jour dans le dossier Update.",
        "Zum Aktualisieren von smackleOS kopiere die Update-Datei in den Ordner Update.",
        "smackleOS を更新するには、更新ファイルを Update フォルダーにコピーしてください。",
        "Per aggiornare smackleOS, copia il file di aggiornamento nella cartella Update.",
        "Để cập nhật smackleOS, hãy chép tệp cập nhật vào thư mục Update.",
        "smackleOS를 업데이트하려면 업데이트 파일을 Update 폴더에 복사하세요.",
    ),
    'sysupdate.no_program': (
        "Copy the update file to the Update folder, then restart the handheld.",
        "请将更新文件复制到 Update 文件夹，然后重启掌机。",
        "Copia el archivo de actualización en la carpeta Update y reinicia la consola.",
        "Copie o arquivo de atualização para a pasta Update e reinicie o console.",
        "Copiez le fichier de mise à jour dans le dossier Update, puis redémarrez la console.",
        "Kopiere die Update-Datei in den Ordner Update und starte die Konsole neu.",
        "更新ファイルを Update フォルダーにコピーして、本体を再起動してください。",
        "Copia il file di aggiornamento nella cartella Update, poi riavvia la console.",
        "Hãy chép tệp cập nhật vào thư mục Update rồi khởi động lại máy.",
        "업데이트 파일을 Update 폴더에 복사한 뒤 기기를 다시 시작하세요.",
    ),
    'web.update.off': (
        "%s",
        "%s",
        "%s",
        "%s",
        "%s",
        "%s",
        "%s",
        "%s",
        "%s",
        "%s",
    ),
    'pico8.point_how': (
        "Copy the Raspberry Pi zip you bought to Bios/PICO-8.",
        "将你购买的 Raspberry Pi 版 zip 复制到 Bios/PICO-8。",
        "Copia el zip de Raspberry Pi que compraste en Bios/PICO-8.",
        "Copie o zip de Raspberry Pi que você comprou para Bios/PICO-8.",
        "Copiez le zip Raspberry Pi que vous avez acheté dans Bios/PICO-8.",
        "Kopiere das gekaufte Raspberry-Pi-Zip nach Bios/PICO-8.",
        "購入した Raspberry Pi 版の zip を Bios/PICO-8 にコピーしてください。",
        "Copia lo zip per Raspberry Pi che hai comprato in Bios/PICO-8.",
        "Chép tệp zip cho Raspberry Pi bạn đã mua vào Bios/PICO-8.",
        "구매한 Raspberry Pi용 ZIP을 Bios/PICO-8에 복사하세요.",
    ),
    'portmaster.need_wifi': (
        "Connect to Wi-Fi to download it.",
        "请连接 Wi-Fi 下载。",
        "Conéctate al Wi-Fi para descargarlo.",
        "Conecte-se ao Wi-Fi para baixar.",
        "Connectez-vous au Wi-Fi pour le télécharger.",
        "Verbinde dich mit dem WLAN, um es zu laden.",
        "Wi-Fi に接続してダウンロードしてください。",
        "Connettiti al Wi-Fi per scaricarlo.",
        "Hãy kết nối Wi-Fi để tải về.",
        "Wi-Fi에 연결해 다운로드하세요.",
    ),
    'portmaster.needs_system': (
        "PortMaster needs a newer smackleOS system.",
        "PortMaster 需要更新版本的 smackleOS 系统。",
        "PortMaster necesita un smackleOS más reciente.",
        "O PortMaster precisa de um sistema smackleOS mais recente.",
        "PortMaster a besoin d'un système smackleOS plus récent.",
        "PortMaster braucht ein neueres smackleOS-System.",
        "PortMaster には新しい smackleOS システムが必要です。",
        "PortMaster richiede un sistema smackleOS più recente.",
        "PortMaster cần hệ thống smackleOS mới hơn.",
        "더 새로운 smackleOS 시스템이 필요합니다.",
    ),
    'link.adapters': (
        "Each needs Wi-Fi.",
        "两台都需要 Wi-Fi。",
        "Cada una necesita Wi-Fi.",
        "Cada um precisa de Wi-Fi.",
        "Chacune a besoin du Wi-Fi.",
        "Jeder braucht WLAN.",
        "どちらも Wi-Fi が必要です。",
        "Ognuna ha bisogno del Wi-Fi.",
        "Mỗi máy cần Wi-Fi.",
        "양쪽 모두 Wi-Fi가 필요합니다.",
    ),
    'link.fail_cable': (
        "No link on the cable. Choose Join on the other handheld, then Host here.",
        "线缆上没有连接。请先在另一台掌机上选择加入，再在这里主持。",
        "No hay enlace por el cable. Elige Unirse en la otra consola y luego Anfitrión aquí.",
        "Sem conexão pelo cabo. Escolha Entrar no outro console e depois Hospedar aqui.",
        "Aucune liaison par le câble. Choisissez Rejoindre sur l'autre console, puis Héberger ici.",
        "Keine Verbindung per Kabel. Erst Beitreten auf der anderen Konsole, dann hier Hosten.",
        "ケーブルで通信できません。もう一台の本体で参加を選び、こちらでホストしてください。",
        "Nessun collegamento sul cavo. Scegli Unisciti sull'altra console, poi Ospita qui.",
        "Cáp chưa nối được. Chọn Vào phòng trên máy kia, rồi Tạo phòng ở đây.",
        "케이블 연결이 없습니다. 상대 기기에서 참여한 뒤 여기서 방을 만드세요.",
    ),
    'link.fail_cable_join': (
        "No link on the cable. Choose Join here, then Host on the other handheld.",
        "线缆上没有连接。请先在这里选择加入，再在另一台掌机上主持。",
        "No hay enlace por el cable. Elige Unirse aquí y luego Anfitrión en la otra consola.",
        "Sem conexão pelo cabo. Escolha Entrar aqui e depois Hospedar no outro console.",
        "Aucune liaison par le câble. Choisissez Rejoindre ici, puis Héberger sur l'autre console.",
        "Keine Verbindung per Kabel. Hier Beitreten, dann Hosten auf der anderen Konsole.",
        "ケーブルで通信できません。こちらで参加を選び、もう一台の本体でホストしてください。",
        "Nessun collegamento sul cavo. Scegli Unisciti qui, poi Ospita sull'altra console.",
        "Cáp chưa nối được. Chọn Vào phòng ở đây, rồi Tạo phòng trên máy kia.",
        "케이블 연결이 없습니다. 여기서 참여한 뒤 상대 기기에서 방을 만드세요.",
    ),
}
OWN = {'about.the_name': NAME, 'about.story': STORY} | {k: dict(zip(LANGS, v)) for k, v in TEXTS.items()}
KO_HELLO = ('Zyper예요', 'Smackle이에요')
GONE = re.compile(r'about\.(support|support_\w+|thanks_tips|thanks_tips_list)$')


def named(text):
    text = text.replace('zyperos.com/board', f'github.com/{REPO}').replace('zyperos.local', 'smackleos.local')
    text = text.replace('ZyperOS', 'smackleOS').replace(*KO_HELLO)
    return re.sub(r'Zyper(?![A-Za-z]*OS)', 'Smackle', text)


def strings(folder):
    values = {}
    for path in sorted(folder.glob('*.txt')):
        blocks = re.split(r'(?m)^(?=\[)', path.read_text())
        out = []
        for block in blocks:
            sid = re.match(r'\[([^\]]+)\]', block)
            sid = sid and sid[1]
            if sid and GONE.match(sid):
                continue
            lines = block.split('\n')
            for i, line in enumerate(lines):
                m = re.match(r'([A-Za-z-]+)((?:\.\w+)?) = (.*)$', line)
                if not sid or not m or m[1] == 'note':
                    continue
                if m[1] not in LANGS:
                    sys.exit(f'{path}: {sid} has the unknown language {m[1]}')
                text = OWN.get(sid, {}).get(m[1]) or named(m[3])
                if sid == 'about.licenses':
                    if 'Licenses/' not in text:
                        sys.exit('about.licenses names no folder')
                    text = text.replace('Licenses/', '/usr/share/licenses')
                values[sid, m[1]] = text
                lines[i] = f'{m[1]}{m[2]} = {text}'
            out.append('\n'.join(lines))
        path.write_text(''.join(out))
    if any((k, lang) not in values for k in OWN for lang in LANGS):
        sys.exit('A text this file replaces is gone')
    # The idea's code opens the same page as a bug's
    path = folder/'report.txt'
    text = path.read_text()
    for lang in LANGS:
        old = f'{lang} = ' + values['report.idea_scan', lang]
        if text.count(old) != 1:
            sys.exit(f'report.idea_scan: no single {lang} text')
        text = text.replace(old, f'{lang} = ' + values['report.scan', lang])
    path.write_text(text)
    left = [k for k, v in values.items() if re.search('zyper', v, re.I) and k[0] not in ('about.the_name', 'about.story')]
    if left:
        sys.exit(f'The old name is left in {left}')


def once(text, old, new):
    if text.count(old) != 1:
        sys.exit(f'Not found once: {old[:70]}')
    return text.replace(old, new)


def web(folder):
    app = folder/'app.js'
    text = app.read_text()
    text = once(text, "'https://api.github.com/repos/tarikbc/ZyperOS/releases/latest'",
                f"'https://api.github.com/repos/{REPO}/releases/latest'")
    text = once(text, "'https://api.github.com/repos/tarikbc/ZyperOS/releases?per_page=30'",
                f"'https://api.github.com/repos/{REPO}/releases?per_page=30'")
    # No server takes logs: the page offers the file and the issue's form
    text = once(text, "\t$('reportopen').hidden = true;\n}\n",
                "\t$('reportlink').href = report.link;\n\t$('reportopen').hidden = !report.link;\n}\n")
    start = text.index("$('reportgo').addEventListener(")
    end = text.index('const thumb = ', start)
    app.write_text(text[:start] + text[end:])
    page = folder/'index.html'
    page.write_text(once(page.read_text(),
        '        <button id="reportgo" type="button" class="btn pri" data-t="report.send"></button>\n', ''))
    for path in sorted(folder.rglob('*.html')):
        text = re.sub(r'(<title>|alt=")ZyperOS', r'\1smackleOS', path.read_text())
        # The new logo is wider
        path.write_text(text.replace('width="145" height="40"', 'width="249" height="40"'))


root = pathlib.Path(sys.argv[1])
found = False
if (root/'res/strings').is_dir():
    strings(root/'res/strings')
    found = True
if (root/'res/web/app.js').is_file():
    web(root/'res/web')
    found = True
if not found:
    sys.exit(f'{root} has neither texts nor web pages')
