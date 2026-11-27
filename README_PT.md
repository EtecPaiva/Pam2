# TomboSeguro — Android

Aplicativo Android nativo que monitora o acelerômetro do telefone e registra possíveis quedas em um banco de dados SQLite local.

## O que o aplicativo faz

- Lê o acelerômetro diretamente pelo Android. Não precisa abrir phyphox ou Physics Toolbox.
- Continua monitorando com a tela apagada enquanto o usuário inicia e mantém ativo o serviço em primeiro plano.
- Mostra uma notificação permanente enquanto está monitorando, com opção de parar.
- Procura uma sequência de **queda livre + impacto**.
- Salva cada evento detectado no SQLite do próprio celular com data, hora, intensidade estimada do impacto e duração da queda livre.
- Exibe o histórico salvo.
- Tem um botão **Registrar evento de TESTE** para confirmar que o banco de dados está gravando. Esse registro é marcado como TESTE e não conta como queda detectada.

## Como a queda é identificada

O aplicativo usa apenas o acelerômetro:

1. Calcula o módulo da aceleração: `√(X² + Y² + Z²)`.
2. Converte o resultado para unidades de gravidade (`g`).
3. Considera possível queda livre quando o módulo fica abaixo de `0,55 g` por pelo menos `120 ms`.
4. Depois disso, procura um impacto de pelo menos `2,5 g` nos próximos `1.500 ms`.
5. Quando encontra a sequência, salva o evento no banco de dados. Há um intervalo de segurança de 8 segundos para evitar duplicações do mesmo impacto.

Os limites são **iniciais**, não valores universalmente corretos. A sensibilidade depende do modelo, da altura da queda, da capa, do tipo de piso e da taxa real de amostragem do sensor. Uma queda em cama/sofá pode não gerar impacto suficiente; uma pancada forte sem queda livre pode não ser reconhecida. O aplicativo não promete detectar 100% das quedas.

## Dados e privacidade

- Os eventos são gravados no banco `tomboseguro.db`, dentro do armazenamento privado do aplicativo.
- Não há servidor, conta, internet ou envio de dados.
- Os dados permanecem no aparelho até que os dados do aplicativo sejam apagados ou ele seja desinstalado.
- O horário salvo usa o relógio do próprio telefone.

## Como instalar/compilar no Windows

### Opção A — Android Studio

1. Instale o Android Studio e o Android SDK Platform 35.
2. Abra a pasta `TomboSeguro` no Android Studio.
3. Aguarde a sincronização do Gradle. O projeto usa Android Gradle Plugin 8.7.3, Gradle 8.9 e Java 17.
4. Se o projeto ainda não tiver os arquivos do Gradle Wrapper, execute o arquivo `preparar_e_compilar.bat` uma vez. Ele baixa o Gradle 8.9, cria o Wrapper e compila o APK.
5. O APK de depuração será salvo em `app\build\outputs\apk\debug\app-debug.apk`.

### Opção B — script automático

1. Instale Android Studio (com Android SDK Platform 35) e Java 17.
2. Extraia o ZIP do projeto.
3. Dê dois cliques em `preparar_e_compilar.bat`.
4. Aguarde o download do Gradle e a compilação. É necessário ter conexão com a internet na primeira execução.
5. Instale `app\build\outputs\apk\debug\app-debug.apk` no Samsung A14.

O script procura o SDK em `ANDROID_HOME`, `ANDROID_SDK_ROOT` ou no caminho padrão `%LOCALAPPDATA%\Android\Sdk`.

## Como usar no Samsung Galaxy A14

1. Instale e abra o TomboSeguro.
2. Toque em **Iniciar monitoramento** e autorize as notificações.
3. Confirme que aparece **Monitoramento ATIVO** e que existe uma notificação permanente.
4. Bloqueie a tela. O serviço deve continuar ativo enquanto o Android/Samsung permitir a execução em segundo plano.
5. Para encerrar, toque em **Parar monitoramento** no aplicativo ou na notificação.
6. Abra **Histórico de eventos** para consultar as datas e horas registradas.

### Ajustes de bateria da Samsung

A economia de bateria pode encerrar ou restringir serviços. Para testar com mais consistência, abra as configurações do Android para o TomboSeguro e permita uso de bateria sem restrições/sem otimização, se essa opção estiver disponível. O nome do menu pode mudar conforme a versão do One UI.

## Teste seguro

Use primeiro o botão **Registrar evento de TESTE**. Ele verifica a gravação no banco sem precisar derrubar o telefone. Para calibrar a detecção real, faça testes controlados com um aparelho de teste ou superfície bem acolchoada; não arrisque danificar seu telefone.

## Limitações importantes

- O app detecta uma possível **queda do telefone**, não a queda de uma pessoa.
- Ele não usa giroscópio nem magnetômetro; depende do acelerômetro.
- O serviço precisa ser iniciado pelo usuário e mantém uma notificação visível. Não é um monitoramento oculto.
- O Android e a camada de economia de energia da Samsung ainda podem interromper serviços em algumas condições. Não há garantia absoluta de execução contínua.
- Esta é uma primeira versão experimental e não é um sistema certificado de segurança ou proteção contra perda/dano do aparelho.

## Tecnologias

- Kotlin nativo para Android
- `SensorManager` / `TYPE_ACCELEROMETER`
- Foreground Service com tipo `specialUse` para o monitoramento contínuo iniciado pelo usuário
- SQLite (`SQLiteOpenHelper`) para salvar o histórico
