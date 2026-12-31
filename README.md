# LumeCam · Câmeras do Tio

**[Abrir demonstração / Open demo](https://pedrommp88-design.github.io/central-cameras./)** · [English demo](https://pedrommp88-design.github.io/central-cameras./?lang=en) · [Testar uma câmera / Report a device](https://github.com/pedrommp88-design/central-cameras./issues/new?template=device.yml)

LumeCam é a nova edição do Câmeras do Tio para Android. O app reproduz câmeras compatíveis na rede local. O site usa imagens ilustrativas.

LumeCam is the new Android edition of Câmeras do Tio, a viewer for local cameras. The website uses demo images. Device compatibility depends on model and firmware.

## Instalação e controles / Installation and controls

**Mantenha a v5 instalada.** A versão antiga foi assinada com uma chave temporária. LumeCam usa um identificador de aplicativo diferente. Cadastre as câmeras novamente e teste o vídeo. Fotos e configurações antigas não são importadas.

- Deslize a barra abaixo do título para buscar por nome ou marca, filtrar favoritas, ordenar ou ocultar prévias. A opção de ocultar interrompe novas capturas automáticas e preserva as miniaturas antigas no armazenamento local.
- Toque na estrela do cartão para editar ou favoritar. Segurar o cartão também abre a edição.
- Abra **⋮** no vídeo para reconectar, preencher o quadro, trocar de câmera ou voltar à lista após 5, 15, 30 ou 60 minutos. Desligue a sirene antes de trocar de câmera.
- O vídeo leve é opcional em oito perfis. Se o reprodutor indicar erro, o app volta ao vídeo original. Toque no aviso de falha para tentar de novo.

**Keep v5 installed.** LumeCam installs separately because the previous build used a temporary signing key. Add cameras again and verify playback. Earlier settings are not imported. Swipe the list toolbar for search, favorites, sorting and preview privacy. Use the star for editing and the viewer menu for manual reconnect, framing, stream choice, camera switching and sleep timer.

## Primeira contribuição / First contribution

| Tenho / I have | Como ajudar / How to help |
| --- | --- |
| Navegador / Browser | [Corrigir navegação por teclado no celular / Improve mobile keyboard navigation](https://github.com/pedrommp88-design/central-cameras./issues/2) |
| Kotlin | [Testar resultados divergentes por recurso / Test mixed observations](https://github.com/pedrommp88-design/central-cameras./issues/1) |
| Câmera própria / My own camera | [Registrar um teste real / Report a real test](https://github.com/pedrommp88-design/central-cameras./issues/new?template=device.yml) → [Registro / Evidence log](COMPATIBILITY.md) |

Para enviar código, escolha uma tarefa aberta, crie um fork e abra um PR para a branch principal com os passos de teste. Nunca inclua senhas ou imagens privadas.

For code changes, pick an open task, fork the repository and open a PR against main with your test steps. Never include passwords or private images.

[Guia / Guide](CONTRIBUTING.md) · [Biblioteca Kotlin / Kotlin source](app/src/main/java/br/tio/cameras/compat/DeviceReport.kt) · [Atividade do projeto / Project activity](https://github.com/pedrommp88-design/central-cameras./actions/workflows/project-activity.yml)

## App Android / Android app

**Android 8.0+ · Kotlin · ONVIF · RTSP**  
[Baixar APK / Download APK](../../releases/latest) · [Testes / Tests](../../actions/workflows/unit-tests.yml) · [Contribuir / Contribute](CONTRIBUTING.md) · [MIT](LICENSE)

Veja câmeras de marcas diferentes no mesmo app Android usando a rede local. O QR code ajuda a preencher os dados da câmera. A reprodução depende do modelo, do firmware e dos protocolos habilitados.

## Do cadastro à imagem ao vivo • From setup to live view

```mermaid
flowchart TD
    A[Adicionar câmera • Add camera] --> B{Como conectar? • Setup}
    B -->|QR + Wi-Fi| C[Busca local • Local discovery]
    B -->|IP| D[Opções avançadas • Manual setup]
    C --> E[Selecionar e salvar • Select and save]
    D --> E
    E --> F[Lista de câmeras • Camera list]
    F --> G[Vídeo ao vivo • Live RTSP video]
```

## Primeiros passos

1. Conecte o celular e a câmera à mesma rede Wi-Fi. Use apenas câmeras que você tem autorização para acessar.
2. Em **Releases**, baixe `cameras-do-tio.apk`. O fluxo de publicação gera uma versão de depuração.
3. Toque em **Adicionar câmera** e em **Escanear QR code da câmera**. Aponte para a etiqueta. Se a busca encontrar várias câmeras, selecione a desejada.
4. Dê um nome, como **Portão**, confira a conta local da câmera e toque em **Salvar câmera**. Abra o cartão para ver o vídeo.

**A câmera não apareceu?** Verifique ONVIF ou RTSP no aplicativo do fabricante. Na Tapo, procure Configurações → Avançado → Conta da câmera. Em **Opções avançadas**, você também pode informar o IP local. O app foi pensado para uso na rede local.

Existem 14 perfis de marca, incluindo Reolink, Axis, Amcrest, Intelbras, Hikvision, Dahua, Imou, Tapo, Ezviz e Yoosee. Um perfil indica um caminho de vídeo conhecido. A compatibilidade precisa ser verificada por modelo. Fala e controles de movimento também dependem do equipamento.

## English quick start

View cameras from different manufacturers in one Android app on your local network. Use only cameras you own or are authorized to access.

1. Connect the phone and camera to the same Wi-Fi network. Download the debug APK from **Releases**.
2. Tap **Adicionar câmera** (Add camera), then **Escanear QR code da câmera** (Scan camera QR code). Select your camera if several appear.
3. Enter a name, check the local camera credentials and tap **Salvar câmera** (Save camera). Open its card for live video.
4. If discovery fails, check the manufacturer's ONVIF or RTSP settings. Enter a local IP under **Opções avançadas** (Advanced options) if needed.

Presets are starting points. Video, two-way audio and movement controls vary by model and firmware. Keep passwords, QR codes, snapshots and full stream URLs out of bug reports. Nunca compartilhe esses dados em issues.

## Arquitetura • Architecture

| Código / Source | Responsabilidade | Responsibility |
| --- | --- | --- |
| [AddCameraActivity.kt](app/src/main/java/br/tio/cameras/AddCameraActivity.kt) | Cadastro e seleção | Setup and selection |
| [Camera.kt](app/src/main/java/br/tio/cameras/Camera.kt) | Perfis e dados locais | Presets and local data |
| [Onvif.kt](app/src/main/java/br/tio/cameras/Onvif.kt) | Integração ONVIF | ONVIF integration |
| [Players.kt](app/src/main/java/br/tio/cameras/Players.kt) | Vídeo com Media3 | Media3 playback |
| [ViewerActivity.kt](app/src/main/java/br/tio/cameras/ViewerActivity.kt) | Tela ao vivo | Live view |

## Compilar e testar • Build and test

JDK 17 · Gradle 8.9 · Android SDK 34. Execute na raiz do projeto / Run from the repository root.

```sh
gradle :app:testDebugUnitTest --no-daemon
gradle :app:assembleDebug --no-daemon
```

APK → `app/build/outputs/apk/debug/app-debug.apk`

[BrandPathTest](app/src/test/java/br/tio/cameras/BrandPathTest.kt) verifica os perfis de vídeo e marcas desconhecidas sem usar uma câmera. A reprodução em aparelhos reais exige testes separados.

The unit tests check preset mappings and unknown brands offline. They do not establish device compatibility. The **Android unit tests** workflow runs on relevant pull requests or by manual request. **Gerar APK** publishes the debug APK on eligible pushes or manual runs.

## Licença • License

Código original sob [MIT](LICENSE). Original project code is MIT licensed. Third-party dependencies retain their own licenses.
