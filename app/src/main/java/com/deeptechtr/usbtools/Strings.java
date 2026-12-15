package com.deeptechtr.usbtools;

import java.util.HashMap;
import java.util.Map;

/**
 * Full 6-Language Localization Engine:
 * 0=TR (Türkçe), 1=EN (English), 2=ES (Español), 3=PT (Português), 4=RU (Русский), 5=ID (Indonesia)
 */
public class Strings {
    public static int langIndex = 0;
    private static final String[] CODES = {"TR", "EN", "ES", "PT", "RU", "ID"};
    private static final Map<String, String[]> DICT = new HashMap<>();

    static {
        // Bottom Nav & Section Headers
        add("Disk", "Disk", "Disco", "Disco", "Диск", "Disk");
        add("Oyun", "Gaming", "Juegos", "Jogos", "Игры", "Game");
        add("Tanılama", "Diag", "Diag", "Diag", "Тест", "Diag");
        add("Pro", "Pro", "Pro", "Pro", "Про", "Pro");
        add("Disk Yönetimi", "Disk Management", "Gestión de Disco", "Gestão de Disco", "Управление диском", "Manajemen Disk");
        add("Oyun Araçları", "Gaming Tools", "Herramientas de Juegos", "Ferramentas de Jogos", "Игровые инструменты", "Alat Game");
        add("Tanılama & İleri Düzey Araçlar", "Diagnostics & Pro Tools", "Diagnóstico y Herramientas Pro", "Diagnóstico e Ferramentas Pro", "Диагностика и Про-инструменты", "Diagnostik & Alat Pro");
        add("Amiral Gemisi & Otomasyon", "Flagship & Automation", "Herramientas Avanzadas", "Ferramentas Avançadas", "Продвинутые функции", "Fitur Unggulan & Otomasi");

        // Device Card
        add("Bağlı USB Cihazı Yok.", "No Device Connected.", "Ningún dispositivo USB conectado.", "Nenhum dispositivo USB conectado.", "USB-устройство не подключено.", "Tidak Ada Perangkat USB.");
        add("USB OTG taramak için dokunun", "Tap to scan USB OTG Mass Storage", "Toca para escanear USB OTG", "Toque para escanear USB OTG", "Нажмите для поиска USB OTG", "Ketuk untuk memindai USB OTG");
        add("Çıkar", "Eject", "Expulsar", "Ejetar", "Извлечь", "Keluarkan");
        add("● Cihaz: ", "● Device: ", "● Dispositivo: ", "● Dispositivo: ", "● Устройство: ", "● Perangkat: ");

        // Disk Menu Items
        add("USB Biçimlendir (Format)", "Format USB", "Formatear USB", "Formatar USB", "Форматировать USB", "Format USB");
        add("Bölüm Sihirbazı (Partition Wizard)", "Partition Wizard", "Asistente de Particiones", "Assistente de Partições", "Мастер разделов", "Wizard Partisi");
        add("Yedekle / Geri Yükle & ISO Yazıcı", "Backup / Restore & ISO Writer", "Respaldo / Restaurar y Grabador ISO", "Backup / Restaurar e Gravador ISO", "Бэкап / Восстановление и ISO", "Backup / Restore & Penulis ISO");
        add("Ventoy Multiboot Yöneticisi", "Ventoy Multiboot Manager", "Gestor Ventoy Multiboot", "Gerenciador Ventoy Multiboot", "Менеджер Ventoy Multiboot", "Manajer Ventoy Multiboot");
        add("Güvenli Silme (Wipe USB)", "Wipe USB (Secure Erase)", "Borrado Seguro (Wipe USB)", "Limpeza Segura (Wipe USB)", "Безопасная очистка USB", "Hapus Aman (Wipe USB)");
        add("USB Birleştirici (Defragmenter)", "USB Defragmenter", "Desfragmentador USB", "Desfragmentador USB", "Дефрагментация USB", "Defragmenter USB");

        // Gaming Menu Items
        add("Oyun Dönüştürücü", "Game Converter", "Conversor de Juegos", "Conversor de Jogos", "Конвертер игр", "Konverter Game");

        // Diagnostics Menu Items
        add("Cihaz Bilgisi (Device Info)", "Device Info", "Información del Dispositivo", "Informações do Dispositivo", "Информация об устройстве", "Info Perangkat");
        add("Hız Testi (Benchmark)", "Benchmark", "Prueba de Velocidad", "Teste de Velocidade", "Тест скорости", "Uji Kecepatan");
        add("Sahte USB Testi (H2testw)", "Fake Flash Detector (H2testw)", "Detector de USB Falso", "Detector de USB Falso", "Проверка фальшивых USB", "Detektor USB Palsu");
        add("S.M.A.R.T. Sağlık Monitörü", "S.M.A.R.T. Health Monitor", "Monitor de Salud S.M.A.R.T.", "Monitor de Saúde S.M.A.R.T.", "Монитор S.M.A.R.T.", "Monitor Kesehatan S.M.A.R.T.");
        add("RAW Dosya Kurtarma (File Carving)", "RAW File Recovery (Carving)", "Recuperación de Archivos RAW", "Recuperação de Arquivos RAW", "Восстановление RAW-файлов", "Pemulihan File RAW");
        add("Bozuk Blok Kontrolü (Bad Blocks)", "Bad Blocks Check", "Comprobar Bloques Dañados", "Verificar Blocos Defeituosos", "Проверка битых блоков", "Cek Blok Rusak");
        add("Ham Sektör & Hex Görüntüleyici", "Raw Hex / Sector Viewer", "Visor Hex y Sectores", "Visualizador Hex e Setores", "Просмотр Hex и секторов", "Penampil Hex & Sektor");

        // Pro Menu Items
        add("İnternet Arama & Dosya İndirici", "Web Search & File Downloader", "Buscador Web y Descargas", "Busca Web e Downloads", "Поиск и загрузчик файлов", "Pencarian Web & Pengunduh");
        add("Rootless Dosya Yöneticisi", "Rootless File Browser", "Explorador de Archivos", "Explorador de Arquivos", "Файловый менеджер", "Penjelajah File USB");
        add("USB-to-USB Klonlama (Hub)", "USB-to-USB Direct Clone", "Clonación USB a USB", "Clonagem USB para USB", "Клонирование USB-на-USB", "Kloning USB-ke-USB");
        add("OS & Kurtarma ISO Merkezi", "OS & Recovery ISO Hub", "Centro de ISO y Rescate", "Central de ISO e Resgate", "Центр образов ISO", "Pusat ISO & Pemulihan");
        add("AES-256 Şifreli USB Kasası", "AES-256 Encrypted Vault", "Bóveda Cifrada AES-256", "Cofre Criptografado AES-256", "Шифрованное хранилище AES-256", "Brankas Enkripsi AES-256");
        add("Wi-Fi Üzerinden Paylaş (HTTP)", "Wi-Fi USB Share (HTTP)", "Compartir USB por Wi-Fi", "Compartilhar USB via Wi-Fi", "Общий доступ по Wi-Fi", "Berbagi USB via Wi-Fi");
        add("Tek Tıkla Akıllı Profiller", "One-Click Smart Presets", "Perfiles Inteligentes", "Perfis Inteligentes", "Умные профили", "Profil Pintar 1-Klik");

        // Common Actions
        add("Panoya kopyalandı!", "Copied to clipboard!", "¡Copiado al portapapeles!", "Copiado para a área de transferência!", "Скопировано в буфер!", "Disalin ke papan klip!");
        add("Çıkmak için tekrar geri basın", "Press back again to exit", "Pulsa atrás de nuevo para salir", "Pressione voltar novamente para sair", "Нажмите еще раз для выхода", "Tekan kembali lagi untuk keluar");
        add("USB bağlı değil.", "USB not connected.", "USB no conectado.", "USB não conectado.", "USB не подключен.", "USB tidak terhubung.");
    }

    private static void add(String tr, String en, String es, String pt, String ru, String id) {
        DICT.put(en, new String[]{tr, en, es, pt, ru, id});
    }

    public static void nextLanguage() {
        langIndex = (langIndex + 1) % CODES.length;
    }

    public static String langBadge() {
        return CODES[langIndex];
    }

    public static String t(String tr, String en) {
        if (langIndex == 0) return tr;
        if (langIndex == 1) return en;
        String[] entry = DICT.get(en);
        if (entry != null && langIndex < entry.length) {
            return entry[langIndex];
        }
        return en;
    }

    public static String t6(String tr, String en, String es, String pt, String ru, String id) {
        switch (langIndex) {
            case 0: return tr;
            case 2: return es;
            case 3: return pt;
            case 4: return ru;
            case 5: return id;
            default: return en;
        }
    }
}
