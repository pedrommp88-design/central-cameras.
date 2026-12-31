# Device reports · Relatos de compatibilidade

[Report a device / Relatar teste](../../issues/new) · [Kotlin source](app/src/main/java/br/tio/cameras/compat/DeviceReport.kt) · [Tests](app/src/test/java/br/tio/cameras/compat/DeviceReportTest.kt)

## Como participar

Use uma câmera própria ou autorizada. Não é preciso comprar equipamento. Se não tiver uma câmera, veja as tarefas de código e documentação abaixo.

1. Confira as [issues](../../issues) para evitar duplicar um relato. Use a mesma versão do app para cada comparação.
2. Informe modelo, firmware, Android e versão do APK. Omita endereços, dados de acesso, QR codes, números de série, imagens e logs brutos.
3. Teste descoberta e vídeo separadamente. Anote áudio e movimento somente quando puder testar. Use **funcionou**, **falhou** ou **não testado**. Descreva os passos para reproduzir uma falha.
4. Para contribuir via pull request, adicione uma linha à tabela com um link para o relato público. Preserve evidências divergentes. Um perfil no código não confirma compatibilidade.

## How to help

Check existing issues first. Only test equipment you own or have permission to use. Share model, firmware, Android version and app version. Remove addresses, credentials, QR codes, serial numbers, images and raw logs. Record each feature independently. Submit a pull request with the row and a link to the public report. Keep conflicting evidence visible.

## Registro / Evidence log

Sem relatos documentados no lançamento deste registro. No documented device reports at launch. W = works, F = fails, ? = untested.

| Model | Firmware | Android | App | Discovery | Video | Audio | Movement | Issue |
|---|---|---|---|---|---|---|---|---|

## Kotlin · MIT

Copie [DeviceReport.kt](app/src/main/java/br/tio/cameras/compat/DeviceReport.kt) com a [licença](LICENSE) para a pasta de fontes Kotlin. O arquivo não requer Android nem conexão de rede. Agrupe os relatos por modelo, firmware e versões do app e do Android antes de resumir.

Copy the source and license into your Kotlin project. No Android or network dependencies. Group reports by model, firmware, Android and app version first. This example uses synthetic observations only.

```kotlin
import br.tio.cameras.compat.*

fun main() {
    val rows = listOf(
        DeviceReport(playback = Observation.WORKS),
        DeviceReport(playback = Observation.FAILS)
    )
    val result = summarize(rows)
    check(result.playback.evidence == Evidence.MIXED)
    check(result.audio.evidence == Evidence.UNKNOWN)
}
```

## Primeira contribuição / First contribution

- **Testes / Tests** — add a parameterized test for all four features with mixed observations and verify that each total equals the input size. Nenhum aparelho necessário.
- **Acessibilidade / Accessibility** — test the language switch, brand selector and report link using a keyboard or TalkBack. Document the browser and steps. Confira a ordem de foco e os nomes dos controles.
- **Documentação / Docs** — compare the setup instructions with the Portuguese UI labels and update both translations with the relevant source file. Confira os textos da interface antes de sugerir mudanças.

Run `gradle :app:testDebugUnitTest` for Kotlin changes. Read [CONTRIBUTING.md](CONTRIBUTING.md) before submitting.
