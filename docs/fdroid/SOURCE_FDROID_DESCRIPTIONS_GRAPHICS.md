# Source: https://f-droid.org/docs/All_About_Descriptions_Graphics_and_Screenshots/


  All About Descriptions, Graphics, and Screenshots | F-Droid - Free and Open Source Android App Repository
		F-Droid is under threat. Google is changing the way you install apps on your device. We need your help.
		https://keepandroidopen.org/
          Apps
          News
          Docs
          Issues
          Contribute
          About
All About Descriptions, Graphics, and Screenshots
Applications on F-Droid may provide content for the app store to make their about page more interesting and informative.
This is supported from F-Droid version 0.103 and fdroidserver version 0.8.
Latest tab criteria
Data format    
Image file formats
HTML descriptions
Ways of providing metadata    
In the application’s source repository        
Fastlane structure
Triple-T structure
In the app’s build metadata in an fdroiddata collection
In the F-Droid repo
Precedence
Latest tab criteria
In F-Droid client, since release 1.6, only applications that have all of the following are shown on the Latest tab:
Name
Icon
Summary
Description
License
a What’s New entry for at least one release
at least one graphic (screenshot or a feature graphic)
at least one of the above translated
Learn more at the announcement post.
Data format
Image file formats
Images may be provided in PNG or JPEG format. They must have the ending png, jpg or jpeg.
It is important to note that dangerous and unneeded metadata is stripped from image files before they are included in
the repo. For example, JPEG EXIF data has
security issues, and it is not
needed to display images. This also means that images may be recompressed.
HTML descriptions
The detailed app description may use HTML tags. Note that not all tags are supported by the renderer.
These simple layout tags are supported: b, big, blockquote, br, cite, em, i, li, ol, small, strike, strong, sub, sup, tt, u, ul.
a with href is currently allowed, but might be removed without notice.
Certain tags are explicitly prohibited, namely applet, base, body, button, embed, form, head, html,
 iframe, img, input, link, object, picture, script, source, style, svg and video.
Note that a line break will automatically be converted to a br tag.
You may not make use of JavaScript.
Ways of providing metadata
Adding metadata can be done in the following three ways.
In the application’s source repository
For the official F-Droid repository, it is strongly encouraged to add metadata in the application’s source repo for
the following reasons:
The application’s metadata is under direct control of the repository owners
Metadata from the repository is copied to the F-Droid repo automatically (thus no merge requests are needed)
It is the only way to provide images, such as the app icon or screenshots
F-Droid supports two distinct file structures. These aim to be compatible with existing free software tools that allow publishing applications to Google Play. It is not required to install any of these
tools, the file structure can easily be created manually instead.
Please be aware that texts in the app’s metadata file will override all other descriptive texts provided through the
structures explained below. This affects Name,
Summary, and Description.
Once metadata fields that were previously in the metadata file have been moved to the app’s source repo, please file a
merge request or
issue to remove Summary and Description from the app’s metadata file.
For more details, see the precedence rules described at the end of this file.
F-Droid will only use metadata files from the latest release. This means that fdroidserver will check out the latest
version it knows and scan the repository at the state of that version for metadata files.
All metadata files are completely optional, except for the short summary description as well as the longer full
description. However, apps which do not fulfill certain criteria will not be shown on the Latest tab.
Fastlane structure
The first of the two structures is aiming to be compatible to the
fastlane supply tool.
The basic file structure is as follows. Pay attention to the notes at the right. When this structure is created, it
needs to be place in the correct position as outlined below.
├── en-US                       (en-US is the F-Droid fallback language)
│   ├── short_description.txt   (short description, max 80 chars, mandatory)
│   ├── full_description.txt    (full app description, max 4000 chars, mandatory)
│   ├── title.txt               (app name, max 50 chars)
│   ├── video.txt               (URL to a video introducing the app)
│   ├── images
│   │   ├── icon.png            (app icon)
│   │   ├── featureGraphic.png  (promo banner, shown on top of the app desc in F-Droid client; landscape)
│   │   ├── tvBanner.png        ("icon" for TV devices, currently not used)
│   │   ├── phoneScreenshots
│   │   │   ├── 1.png
│   │   │   ├── 2.png
│   │   │   ...
│   │   ├── sevenInchScreenshots/
│   │   ├── tenInchScreenshots/ (you may add different screenshots for different screen sizes)
│   │   ├── tvScreenshots/
│   │   └── wearScreenshots/
│   └── changelogs
│       ├── 100000.txt          (must correspond to versionCode, literally, no padding)
│       ├── 100100.txt          (if the version code was set to 100100)
│       └── 100101.txt          (max 500 chars)
└── ru                          (other locale codes)
    ...                         (localized metadata is always preferred by the client)
    └── changelogs
        └── 100100.txt
This structure should be placed at one of the following locations from the repository’s root:
metadata/<locale>/
fastlane/metadata/android/<locale>/
Alternatively, if a Gradle build flavor is specified in the Build Metadata, the following location is also supported:
src/<buildFlavor>/fastlane/metadata/android/<locale>/
Or if the sub-directory is specified in the Build Metadata, the following location is also supported:
<subdir>/fastlane/metadata/android/<locale>/
(Some use cases of build flavors and multiple apps inside one repository are currently not properly supported. Follow this issue tracking the implementation of this.)
Note that placing the structure anywhere else, like in the gradle module’s root, won’t work.
Triple-T structure
The second supported structure is compatible with the tool
Triple-T Gradle Play Publisher.
Place the following structure at <module>/src/main/play/ or, for build flavor support, at <module>/src/<buildFlavor>/play/, where <module> is the gradle module of your app (in many cases, this is just the folder app):
├── contact-email.txt                   (Developer email / AuthorEmail)
├── contact-website.txt                 (Developer website / AuthorWebSite)
├── release-notes
│   └── en-US
│       └── default.txt                 (latest changelog)
└── listings
    ├── en-US                           (en-US is the default locale in F-Droid)
    │   ├── title.txt                   (app name, max 50 chars)
    │   ├── short-description.txt       (short description, max 80 chars, mandatory)
    │   ├── full-description.txt        (full app description, max 4000 chars, mandatory)
    │   ├── video-url.txt               (URL to a video introducing the app)
    │   ├── whatsnew                    (alternative changelog location; single file, no .txt)
    │   └── graphics
    │       ├── icon                    (app icon)
    │       │   └── *.(png|jpg)         1 image, usually 512x512
    │       ├── feature-graphic         (promo banner, shown on top of the app desc in F-Droid client)
    │       │   └── *.(png|jpg)         1 image, usually 1024x500
    │       ├── phone-screenshots
    │       │   └── *.(png|jpg)
    │       ├── tablet-screenshots
    │       │   └── *.(png|jpg)
    │       ├── large-tablet-screenshots
    │       │   └── *.(png|jpg)
    │       ├── tv-banner               ("icon" for TV devices, currently not used)
    │       │   └── *.(png|jpg)
    │       ├── tv-screenshots
    │       │   └── *.(png|jpg)
    │       └── wear-screenshots
    │           └── *.(png|jpg)
    ├── de                              (other locales)
        ├── ...
In the app’s build metadata in an fdroiddata collection
Note: This option is only meant for those who host their own repositories. If you are a developer who wants to get
an app into the main F-Droid repository, do not choose this option. Specifically, screenshots may not be added to
the fdroiddata repository.
Metadata files can also be added to any fdroiddata repository of build metadata. The file structure is modelled after
fastlane as well and it looks the same as shown above, with the following additional notes.
Place the structure in the following location: <fdroiddata>/metadata/<packageId>/
For example, for en-US, title.txt would reside in this location:
 <fdroiddata>/metadata/<packageId>/en-US/title.txt
Instead of short_description.txt, the summary file should be named summary.txt.
Instead of full_description.txt, the description file should be named description.txt.
Not following the above two points causes the linter to fail.
In the F-Droid repo
Note: This option is only available to those who host their own repositories.
The ultimate destination for files from the app’s source repo and fdroiddata metadata sub-directories is in the
F-Droid repo. The text all gets included into the index file (aka index-v1.json). All of the graphics files can be
directly included in the repo.
If graphics files are also in the app’s source or fdroiddata, then the files directly in
the repo will be overwritten.
You may not place text files directly in the repo.
For reference, picture files can be placed in the repo at the following locations:
- fdroid
  └── repo
      └── <package-id>
          └── <locale>
              ├── featureGraphic.png
              ├── icon.png
              ├── tvBanner.png
              ├── phoneScreenshots
              │   └── *.png
              ├── sevenInchScreenshots
              │   └── *.png
              ├── tenInchScreenshots
              │   └── *.png
              ├── tvScreenshots
              │   └── *.png
              └── wearScreenshots
                  └── *.png
Precedence
The following general precedence rules are applied when multiple of the above options provide metadata:
The metadata file (i. e. <fdroiddata>/metadata/<packageId>.yml) overwrites fdroiddata files, even localized ones.
The fdroiddata files overwrite metadata from the app source.
For data that is also contained in the APK file like the app’s name, the previous two options both overwrite the
 data from the APK file.
However, the following more specific rule also applies:
Graphic files from the app’s source of fdroiddata overwrites files in the repo.
        العربية
        བོད་སྐད་
        català
        Čeština
        Deutsch
        English
        Español
        euskara
        فارسی
        Français
        עברית
        Hrvatski
        magyar
        Indonesia
        íslenska
        Italiano
        日本語
        한국어
        polski
        Português
        Português do Brasil
        română
        Русский
        shqip
        Türkçe
        Українська
        简体中文
        繁體中文
Find Apps
Donate
    F-Droid is powered by your donations!
    Donate
News
      F-Droid at Droidcon Uganda 2026
      Dec 03, 2026
      fdroid dot link
      Dec 01, 2026
      Small batch cleanup
      Nov 24, 2026
      Two point oh!
      Nov 16, 2026
      Hitting 5K, again
      Nov 09, 2026
Connect
    @fdroidorg@floss.social
© 2010-2026 F-Droid Contributors
	    Edit on GitLab
