package io.leafbooks.reader;

/** In-app reading and third-party service notice, available without a network connection. */
final class Disclaimer {
    private Disclaimer(){}
    static String title(int language){
        return language==1?"免責事項・ご利用上の注意":language==2?"Disclaimer & usage notice":"免责声明与使用须知";
    }
    static String body(int language){
        if(language==1)return
            "1. 著作権と適法な利用\n"+
            "LeafBooks は電子書籍の管理・閲覧ツールです。本プロジェクトは著作権で保護された書籍の配布を目的とするものではありません。書籍、表紙、翻訳等の権利は各権利者に帰属します。利用者は適法に入手し、利用権限のあるコンテンツを使用し、適用される法令・利用条件を遵守してください。\n\n"+
            "2. 第三者サービス\n"+
            "外部の書籍提供元、ウェブサイト、検索・翻訳は各提供者が運営しています。リンク掲載は推奨や提携を意味せず、内容、権利状況、正確性、安全性、継続提供を保証しません。オンライン機能を利用する際、検索語や選択した文章等がサービス提供者に送信される場合があります。機密情報の送信はお控えください。\n\n"+
            "3. データとバックアップ\n"+
            "書棚と読書記録は端末に保存されます。更新、端末故障、データ削除等による紛失に備え、大切な原本とアプリのバックアップを別途保存してください。更新時は同じ署名の公式版を使用してください。\n\n"+
            "4. ソフトウェアの提供条件\n"+
            "本ソフトウェアは現状有姿で提供され、すべての形式・端末での正常動作や無停止、データの完全性を保証するものではありません。適用法令で認められる範囲において、本ソフトウェアの利用に伴う損失について責任を負いません。法令上制限できない責任・利用者の権利は除外されません。詳細はプロジェクトのライセンスをご確認ください。\n\n"+
            "5. お問い合わせ\n"+
            "権利に関するご連絡や不具合の報告は公式リポジトリの Issues へお願いします。公開投稿に個人情報や書籍の全文を含めないでください。第三者の商標は各権利者に帰属し、本プロジェクトは各社の公式製品ではありません。";
        if(language==2)return
            "1. Copyright and lawful use\n"+
            "LeafBooks is a tool for managing and reading ebooks. This project is not intended to distribute copyrighted books. Rights in books, covers, translations and related materials remain with their respective owners. Use only content you are authorized to access, and comply with applicable laws and terms of use.\n\n"+
            "2. Third-party services\n"+
            "External book sources, websites, search and translation are operated by their respective providers. Listing a link does not imply endorsement or affiliation. Their content, rights status, accuracy, safety and availability are not guaranteed. Online features may send your query or selected text to the relevant provider; avoid sending confidential information.\n\n"+
            "3. Data and backups\n"+
            "Your library and reading records are stored on your device. Keep separate copies of important originals and app backups to protect against data loss during updates, device failures or deletion. Use official releases with the same signing certificate when upgrading.\n\n"+
            "4. Software limitations\n"+
            "The software is provided as is, without guarantees of compatibility with every format or device, uninterrupted operation or data integrity. To the extent permitted by applicable law, the project disclaims liability for losses arising from use. Nothing in this notice excludes liability or user rights that cannot lawfully be excluded. See the project license for details.\n\n"+
            "5. Feedback\n"+
            "Report rights concerns or software issues through the official repository's Issues page. Do not include personal information or full ebooks in public reports. Third-party trademarks belong to their respective owners; this is not an official product of those companies.";
        return
            "一、版权与合法使用\n"+
            "LeafBooks 是电子书管理与阅读工具，本项目不以传播受版权保护的书籍为目的。图书、封面、译文等相关权利归各自权利人所有。请仅导入、下载和阅读有权获取的内容，遵守适用法律法规及相关使用条款，不得利用本软件从事侵权或其他违法活动。\n\n"+
            "二、第三方书源与在线服务\n"+
            "外部书源、网站、搜索和翻译由各自服务提供方运营，收录链接不代表认可、授权或合作。本项目不保证其内容、版权状态、准确性、安全性或持续可用性。使用在线功能时，搜索词、所选文字等信息可能发送给相关服务商，请勿发送敏感或保密信息。\n\n"+
            "三、数据与备份\n"+
            "书库和阅读记录保存在设备本地。请妥善保存重要图书原文件，并定期导出备份，以防升级、设备故障或误删造成数据丢失。升级时请使用相同签名的官方发行版。\n\n"+
            "四、软件使用风险\n"+
            "本软件按现状提供，不保证所有格式、设备及系统版本均完全兼容，也不保证运行不中断或数据绝对完整。在适用法律允许的范围内，本项目对因使用本软件产生的损失不承担责任；本声明不排除依法不得限制的责任或用户依法享有的权利。具体开源授权条款以项目许可证为准。\n\n"+
            "五、反馈与权利保护\n"+
            "如发现疑似侵权链接或软件问题，请通过官方仓库 Issues 反馈，公开反馈时请勿上传个人隐私或完整书籍。第三方商标归各自权利人所有，本项目并非相关公司的官方产品。";
    }
}
