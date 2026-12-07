package io.github.tbgardner.fitness.shared.auth.srp

/**
 * Known SRP values, produced with fixed random inputs by AWS's own JavaScript library for Cognito
 * (amazon-cognito-identity-js 6, `AuthenticationHelper`): an independent implementation of the same sign-in. The user pool name
 * is `Example123` and the data is made up.
 */
internal class SrpVector(
    val name: String,
    val password: String,
    val salt: String,
    val privateValue: String,
    val publicValue: String,
    val serverValue: String,
    val key: String,
    val secretBlock: String,
    val timestamp: String,
    val signature: String,
)

internal const val VECTOR_POOL_NAME = "Example123"
internal const val VECTOR_USER_ID = "00000000-0000-4000-8000-000000000001"

internal val SRP_VECTORS =
    listOf(
        SrpVector(
            name = "highbit",
            password = "Lift2026",
            salt = "f3c4fa968a1f153361523d4a5b24ccbf",
            privateValue =
            "6609c69ac712af465cd2bff831a970c599f4e5e3f513dedafc3eaf98cc5822612214a834b05b923d98317898dec76298" +
                "950088bfc440fb55075cfb88e65a4e841bedcda97360b0e9a617c7b47fadde0677d21c8481591be768f564b133b17267" +
                "47255d8bf4942b3cbef0bbdd115317eb8adb92c2247f617b88d827da81c31f15",
            publicValue =
            "62a72cdf74a4c02b3e97e5decbb559cb73cdc9a2112d2164dce43dfc3ddbf44412b7edc01059ec2588c6bc4b1c790886" +
                "1d4900a69fef8f1194063122f04cb2a1a9deceb0a32ab488cb8e55396fc58370a20718458c879ca8c6d6084503dc8ca1" +
                "e49bb2cf3f023f21cb346a5d731683676340adb28a6460809da31b5c18379d69ce765dc674ca17889384b4c56b7a61d8" +
                "67522503d1c826af9f4509f6437f3fd4660db22285a2a25e4c17f5fd4c57ea598e05ab70f58377adb36f3c547eaaaa44" +
                "1c445f8d67971baf48c4a7e25e9780d1888cc2981810f5cbbe6866553abc4d6cc442ec36df426949816ed920b860b669" +
                "4c64b7031072a3df9825b08e383a096397ebeb90132b23e45bb22fb24b10c217609abca5b71c218f89f315290cd8e2ee" +
                "fb09072e2e7f51703ea455cb35ade9e2301c7f06ab7b3f47436c127a096efbfc6930b17dbe123d312b9c2c118a80dbba" +
                "9030c0a7dc4cb50dedf02a7afcf201754d00d4ee62378d8349e233d341b7bf861c7c427963213c2a3ae12c833639df90",
            serverValue =
            "6fdf571446129208d65f2daabb79b47657808da3328e08b174702572518a396247e4796504ec840206637697270ca5b6" +
                "f96695976e316a25ff11807dce51fbf818cd5a54d833fb02f44f835eee12475fa93155e798ce9e59fa1af251f9f2c665" +
                "bc2006d668cfa04ae17593b12eccb2a9550f8d969c9663c9d558b9248eedc58c7b75dbd2ffdc6a22d77ce9dfff101725" +
                "bf76b97364362a8b33a5602744617503ac34283b7ffbb4dc6c7009519ea55c9959c3bff0c6b31cbbecab17876e43c714" +
                "3cf1e667c9675a5cf6705d73214c294ad70178cd929d2162caa22563d1451d759246e07520e91ede4bf35147f7a8ec8b" +
                "63fc8ee251938bdeb258b55fb1bb546130c50b707547acadbf1fdc95739965dedfe0c18b1cd1127a20065d47c18cead6" +
                "2481ac71e3a1a4cb5ad32d6aebcc374e0bb0535b29953bfb928944d9c3967a0d2fb5cc9fa72a60dfd55efbea94283265" +
                "2a560a8c6fe5e65d38f1f9a4595cb9b9e98421388b8d200b979b4fd628a9536a7070ae5273bec9bd96083440c710be85",
            key = "bf9ecd0a126a12b5cb31b7cb1f4debe0",
            secretBlock = "rj3yg+bCZSlceYUeuZ/l+gzFW3ZT50IDqBc3u4VyLRPqE3xSAO7DbBI+Xm/uQomW",
            timestamp = "Sun Dec 6 09:05:03 UTC 2026",
            signature = "VxlVDX5zgzp7QL6he8oTN4/7eG6Ni7M1jhKAwGahtlA=",
        ),
        SrpVector(
            name = "lowbit",
            password = "P\u00e4ssw\u00f6rd-9 \u00fc",
            salt = "0a47edb4d13b026f76a1310c95001281",
            privateValue =
            "3f92690e9f63895642fbb31017687a62e68e534db5955c8cc902f3adfa9931162ab493e21966b77263eb895343d601ac" +
                "8f55abfb03cd08427cce691d1135d40e02a692050549a0e97a2c4ce070dbd96056be6682679858f9be2a9c7c2de04599" +
                "3ad500a2203d8adaeb50d2294be6bf860e87614d077e121801f54147a3d52291",
            publicValue =
            "e2939c12305d5c24b703c0a3ce6de000c3160e8406f1810091785b2eb33cff5267eb7ea2d1b41da259538169c4d73519" +
                "316689358fedba3dfbfff2ade77b7a22c5d8fbef7248471658d9fe7b839348e33eb522c5f0546b54cf3038448b501d4f" +
                "eaad0d7682a4d206cc913bb4fa20fa5d2f7c77d9fec0150b294f5e4bb5a7781e361fae07531e7cdff64a950f428a2574" +
                "b404796a831fa4b057920551b926070d92316741c2f4a6f16b9645396914a5f0be4da4f680e723c83516b2ad287b41c6" +
                "f6f112ac4b4d12f5324787b74a0e7c519253cabacbe17008bd2321e49239ff32fdbf53c05b1566d97d015da3c0060f1a" +
                "3618f28cd6cccdfe615481bf0856fc8fdc0142b47ad907cc8b21fe90ab39f701ac53f43e7c3471309f12a8329fb56579" +
                "9b7027c3fe29d9804b1fc4fa002d9c565a28082800980616e2681714b40c8e635ba1052049afcfbc333f21341c56f9a6" +
                "bc9cf89fa21ecbc249f2d511be2b0de58f073b9ca584026bdd972b85c59a6d2be80f277ce08df5ac5fc5c1b666d3ad9b",
            serverValue =
            "5697f9777d84255bb7e4d53e4a3fbfc4806928ec80106e45e861386df50a317eca8225b1f309d8f6c4443e8d3c75b186" +
                "a319e520e814d33e6ce307ede0fe3ffd2aa85747b0ef791ec7766c0cd73ca5e6d2e510c3cf996584b77f34664aceb547" +
                "1118f5afda0d17b8312f4d5363681e32605a987bbf5433fa3c8b3ce8f989fa6451e2d05b2c7be2f817c32373b64dfab2" +
                "0dead7f2c8c3864b29133ab88512dc09833fcf9def269938bf1c9514e096b72554d0487d0a69282a320ca45e1a44653c" +
                "80689f4e21629ad30ccf358068731be34580b7e12439679920558fc3cd36abbe9b6ebd9958485844801c501a73eafe84" +
                "7d36934c03c80082dce65a68695de4ea9dba67f3724ed6bb2502432c87f28e47c4bcff9b4d561d2991a7a293f907a50d" +
                "5caf724e65e19981a1e8f6998eb8d838b87991f22dfb54ba391da82874a96f11a697f69757a9ef8b6ffd68e9832cbefe" +
                "cd4821666c3220680da1f6384e7de16926879cbe9307cd0774711ecf43316674edefcf148efa507432cdbd799c18dd2a",
            key = "a86b0e93b4b54de419b5fdfe00f7f444",
            secretBlock = "Slt6T8uG1k3MlYYOIypphkQGuJ319zYl2A4mBjFHqpKhYZesZBU7bEipX6YlAfqm",
            timestamp = "Sun Dec 6 09:05:03 UTC 2026",
            signature = "fYKs/dDW625YpUeEXA069PioxGXdfUsP0Jk/xEzLqu8=",
        ),
    )
